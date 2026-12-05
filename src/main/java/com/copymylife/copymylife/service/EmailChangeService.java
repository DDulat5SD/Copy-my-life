package com.copymylife.copymylife.service;

import com.copymylife.copymylife.exception.TooManyRequestsException;
import com.copymylife.copymylife.model.EmailChangeRequest;
import com.copymylife.copymylife.model.User;
import com.copymylife.copymylife.repository.EmailChangeRequestRepository;
import com.copymylife.copymylife.repository.UserRepository;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * SEC-03: changing the sign-in email. The member proves who they are with their current password
 * and the new address proves it is theirs by opening a link sent to it; until then the account
 * keeps its old email. The answer is the same whether or not the new address already has an
 * account (no email is sent then), the link works once, for 30 minutes, and only its hash is
 * stored. Confirming signs every device out and tells the old address.
 */
@Service
public class EmailChangeService {

    static final Duration LINK_LIFETIME = Duration.ofMinutes(30);
    static final int PASSWORD_TRIES = 5;
    static final Duration PASSWORD_WINDOW = Duration.ofMinutes(15);
    private static final String EMAIL = "^[^\\s@]+@[^\\s@]+\\.[^\\s@]{2,}$";

    public static final String REQUESTED_ANSWER =
            "If this email can be used, a confirmation link is on its way to it. Your sign-in email stays the same until you open the link (it expires in 30 minutes).";

    private static final Logger log = LoggerFactory.getLogger(EmailChangeService.class);

    private final UserRepository userRepository;
    private final EmailChangeRequestRepository requestRepository;
    private final PasswordEncoder passwordEncoder;
    private final EmailService emailService;
    private final RequestRateLimiter limiter;
    private final TransactionTemplate transactions;
    private final SecureRandom random = new SecureRandom();
    private final Clock clock = Clock.systemUTC();

    private final ThreadPoolExecutor mailSender = new ThreadPoolExecutor(1, 2, 30, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(100), runnable -> {
                Thread thread = new Thread(runnable, "email-change-mail");
                thread.setDaemon(true);
                return thread;
            }, (runnable, executor) -> log.warn("Email change mail dropped: the send queue is full"));

    private record Pending(Long userId, String newEmail, String token) {
    }

    public EmailChangeService(UserRepository userRepository, EmailChangeRequestRepository requestRepository,
                              PasswordEncoder passwordEncoder, EmailService emailService,
                              RequestRateLimiter limiter, PlatformTransactionManager transactionManager) {
        this.userRepository = userRepository;
        this.requestRepository = requestRepository;
        this.passwordEncoder = passwordEncoder;
        this.emailService = emailService;
        this.limiter = limiter;
        this.transactions = new TransactionTemplate(transactionManager);
    }

    /**
     * Starts a change for the signed-in member. Refuses a missing or wrong current password (after
     * a few wrong ones, for a while), a malformed address and the member's own address; otherwise
     * always answers the same, whether or not a link was sent.
     */
    public void request(String signedInEmail, String newEmail, String currentPassword) {
        User user = userRepository.findByEmail(signedInEmail)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));

        String passwordKey = "email-change-password:" + user.getId();
        OptionalLong wait = limiter.blockedFor(passwordKey, PASSWORD_TRIES);
        if (wait.isPresent()) {
            throw new TooManyRequestsException(wait.getAsLong());
        }

        if (currentPassword == null || currentPassword.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter your current password to change your email");
        }
        if (!passwordEncoder.matches(currentPassword, user.getPassword())) {
            limiter.tryAcquire(passwordKey, PASSWORD_TRIES, PASSWORD_WINDOW);
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Your current password is not correct");
        }
        limiter.forget(passwordKey);

        String address = newEmail == null ? "" : newEmail.trim().toLowerCase(Locale.ROOT);
        if (address.length() > 255 || !address.matches(EMAIL)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Please enter a valid email address");
        }
        if (address.equalsIgnoreCase(user.getEmail())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "That is already your email");
        }

        Optional<Pending> pending = transactions.execute(status -> save(user.getId(), address));
        if (pending != null && pending.isPresent()) {
            mailSender.execute(() -> deliver(pending.get()));
        }
    }

    // A new link replaces any earlier one; none is made for an address another account uses.
    private Optional<Pending> save(Long userId, String address) {
        requestRepository.deleteByUserId(userId);

        if (userRepository.existsByEmailIgnoreCase(address)) {
            return Optional.empty();
        }

        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        Instant now = clock.instant();

        EmailChangeRequest request = new EmailChangeRequest();
        request.setUser(userRepository.getReferenceById(userId));
        request.setNewEmail(address);
        request.setTokenHash(PasswordResetService.hash(token));
        request.setCreatedAt(now);
        request.setExpiresAt(now.plus(LINK_LIFETIME));
        requestRepository.save(request);

        return Optional.of(new Pending(userId, address, token));
    }

    private void deliver(Pending pending) {
        try {
            emailService.sendEmailChangeConfirmation(pending.newEmail(), pending.token());
        } catch (RuntimeException exception) {
            // The account is unchanged; the unusable request is removed so a new one can be made.
            log.warn("Email change confirmation for user {} could not be sent: {}", pending.userId(), exception.getMessage());
            transactions.executeWithoutResult(status -> requestRepository.findByTokenHash(PasswordResetService.hash(pending.token()))
                    .ifPresent(requestRepository::delete));
        }
    }

    /**
     * Opens a confirmation link: the account's sign-in email becomes the new address, every
     * session ends, and the old address is told. A used, expired or unknown link changes nothing.
     */
    public void confirm(String token) {
        String oldEmail = transactions.execute(status -> apply(token));

        try {
            emailService.sendEmailChangedNotice(oldEmail);
        } catch (RuntimeException exception) {
            log.warn("Email change notice could not be sent: {}", exception.getMessage());
        }
    }

    private String apply(String token) {
        EmailChangeRequest request = token == null || token.isBlank() ? null
                : requestRepository.findByTokenHash(PasswordResetService.hash(token)).orElse(null);

        if (request == null || request.getExpiresAt().isBefore(clock.instant())) {
            if (request != null) {
                requestRepository.delete(request);
            }
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This link is invalid or has expired. Ask for a new one from your profile.");
        }

        User user = request.getUser();
        String address = request.getNewEmail();
        requestRepository.delete(request);

        if (userRepository.existsByEmailIgnoreCaseAndIdNot(address, user.getId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This email can no longer be used. Your sign-in email was not changed.");
        }

        String oldEmail = user.getEmail();
        user.setEmail(address);
        user.setTokenVersion(user.currentTokenVersion() + 1);
        userRepository.save(user);
        return oldEmail;
    }

    @PreDestroy
    void stop() {
        mailSender.shutdown();
    }
}
