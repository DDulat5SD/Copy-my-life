package com.copymylife.copymylife.service;

import com.copymylife.copymylife.model.PasswordResetToken;
import com.copymylife.copymylife.model.User;
import com.copymylife.copymylife.repository.PasswordResetTokenRepository;
import com.copymylife.copymylife.repository.UserRepository;
import jakarta.annotation.PreDestroy;
import jakarta.transaction.Transactional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import com.copymylife.copymylife.exception.ExpiredResetTokenException;
import com.copymylife.copymylife.exception.InvalidResetTokenException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

@Service
public class PasswordResetService {

    private static final Logger log = LoggerFactory.getLogger(PasswordResetService.class);

    private final UserRepository userRepository;
    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final EmailService emailService;
    private final TransactionTemplate transactions;

    // Reset emails go out here, after the token is saved, so the answer never waits for the mail
    // provider. A full queue drops the email (logged); the requests are already rate limited.
    private final ThreadPoolExecutor mailSender = new ThreadPoolExecutor(1, 2, 30, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(200), runnable -> {
                Thread thread = new Thread(runnable, "password-reset-mail");
                thread.setDaemon(true);
                return thread;
            }, (runnable, executor) -> log.warn("Password reset email dropped: the send queue is full"));

    // One link to email: the account it belongs to, and the token only the email ever carries.
    private record Issued(Long userId, String email, String token) {
    }

    public PasswordResetService(UserRepository userRepository, PasswordResetTokenRepository passwordResetTokenRepository, PasswordEncoder passwordEncoder, EmailService emailService, PlatformTransactionManager transactionManager) {
        this.userRepository = userRepository;
        this.passwordResetTokenRepository = passwordResetTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.emailService = emailService;
        this.transactions = new TransactionTemplate(transactionManager);
    }

    /**
     * Starts a reset when the address has an account: a new link replaces any earlier one and is
     * emailed in the background. Says nothing about whether the address has an account. If the
     * email cannot be sent, the failure is logged and the unused link is removed again.
     */
    public void requestReset(String email) {
        Optional<Issued> issued = transactions.execute(status -> issue(email));

        if (issued != null && issued.isPresent()) {
            mailSender.execute(() -> deliver(issued.get()));
        }
    }

    private Optional<Issued> issue(String email) {
        Optional<User> account = userRepository.findByLoginEmail(email == null ? null : email.trim());

        if (account.isEmpty()) {
            return Optional.empty();
        }

        User user = account.get();

        passwordResetTokenRepository.deleteExpired(LocalDateTime.now());
        passwordResetTokenRepository.deleteByUser(user);

        String token = UUID.randomUUID().toString();

        PasswordResetToken resetToken = new PasswordResetToken();

        // Only a hash is stored: a copy of the database cannot be used to reset passwords.
        resetToken.setToken(hash(token));
        resetToken.setUser(user);
        resetToken.setExpiresAt(LocalDateTime.now().plusHours(1));

        passwordResetTokenRepository.save(resetToken);

        return Optional.of(new Issued(user.getId(), user.getEmail(), token));
    }

    private void deliver(Issued issued) {
        try {
            emailService.sendPasswordResetEmail(issued.email(), issued.token());
        } catch (RuntimeException exception) {
            log.warn("Password reset email for user {} could not be sent: {}", issued.userId(), exception.getMessage());
            transactions.executeWithoutResult(status -> passwordResetTokenRepository.findByToken(hash(issued.token()))
                    .ifPresent(passwordResetTokenRepository::delete));
        }
    }

    @Transactional
    public void resetPassword(String token, String newPassword) {

        PasswordResetToken resetToken = find(token).orElseThrow(() -> new InvalidResetTokenException("Invalid reset token"));

        if (!PasswordRules.isStrong(newPassword)) {
            throw new IllegalArgumentException(PasswordRules.MESSAGE);
        }

        if (resetToken.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new ExpiredResetTokenException(
                    "Reset token has expired"
            );
        }

        User user = resetToken.getUser();

        user.setPassword(passwordEncoder.encode(newPassword));

        // Every session opened with the old password ends.
        user.setTokenVersion(user.currentTokenVersion() + 1);

        userRepository.save(user);

        passwordResetTokenRepository.delete(resetToken);
    }

    // Links sent before tokens were hashed (stored as they are, valid for at most an hour) still
    // work. Only a token shaped like those (a UUID) is looked up as it is, so a stored hash itself
    // can never be used as a token.
    private Optional<PasswordResetToken> find(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        Optional<PasswordResetToken> hashed = passwordResetTokenRepository.findByToken(hash(token));
        if (hashed.isPresent() || !LEGACY_TOKEN.matcher(token).matches()) {
            return hashed;
        }
        return passwordResetTokenRepository.findByToken(token);
    }

    private static final java.util.regex.Pattern LEGACY_TOKEN =
            java.util.regex.Pattern.compile("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");

    static String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    @PreDestroy
    void stop() {
        mailSender.shutdown();
    }
}
