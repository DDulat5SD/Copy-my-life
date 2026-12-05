package com.copymylife.copymylife.service;

import com.copymylife.copymylife.config.ClientAddress;
import com.copymylife.copymylife.exception.TooManyRequestsException;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Locale;
import java.util.OptionalLong;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * How often sign-in, sign-up and password reset may be tried. Limits per client address stop one
 * machine from trying many accounts; limits per email stop many machines from trying one account
 * and stop reset emails from being sent over and over. Every limit ends with its window, so an
 * account is never locked for good, and the same answer is given whether or not an email has an
 * account. Requests from this machine itself (local development, the tests) skip the address limits;
 * behind Railway no request comes from loopback.
 */
@Component
public class AuthAttemptLimits {

    static final int LOGIN_PER_ADDRESS = 30;
    static final Duration LOGIN_ADDRESS_WINDOW = Duration.ofMinutes(5);
    static final int LOGIN_FAILURES_PER_EMAIL = 10;
    static final Duration LOGIN_FAILURE_WINDOW = Duration.ofMinutes(15);
    static final int REGISTER_PER_ADDRESS = 10;
    static final Duration REGISTER_WINDOW = Duration.ofHours(1);
    static final int FORGOT_PER_ADDRESS = 10;
    static final int FORGOT_PER_EMAIL = 3;
    static final Duration FORGOT_WINDOW = Duration.ofHours(1);
    static final int RESET_PER_ADDRESS = 20;
    static final Duration RESET_WINDOW = Duration.ofMinutes(15);
    static final int AI_PER_MEMBER = 30;
    static final Duration AI_WINDOW = Duration.ofMinutes(1);

    private static final Logger log = LoggerFactory.getLogger(AuthAttemptLimits.class);

    private final RequestRateLimiter limiter;
    private final AtomicBoolean reportedRoute = new AtomicBoolean();

    public AuthAttemptLimits(RequestRateLimiter limiter) {
        this.limiter = limiter;
    }

    // Before a password is checked: refused while this address or this email has had too many tries.
    public void beforeLogin(HttpServletRequest request, String email) {
        perAddress(request, "login", LOGIN_PER_ADDRESS, LOGIN_ADDRESS_WINDOW);
        OptionalLong wait = limiter.blockedFor(failuresKey(email), LOGIN_FAILURES_PER_EMAIL);
        if (wait.isPresent()) {
            throw new TooManyRequestsException(wait.getAsLong());
        }
    }

    public void loginFailed(String email) {
        limiter.tryAcquire(failuresKey(email), LOGIN_FAILURES_PER_EMAIL, LOGIN_FAILURE_WINDOW);
    }

    public void loginSucceeded(String email) {
        limiter.forget(failuresKey(email));
    }

    public void beforeRegister(HttpServletRequest request) {
        perAddress(request, "register", REGISTER_PER_ADDRESS, REGISTER_WINDOW);
    }

    /**
     * Refused (429) when this address asked too often. Otherwise true when a reset email may be
     * sent to this address now; false quietly skips sending, with the usual answer, so it never
     * tells whether the email has an account.
     */
    public boolean beforeForgotPassword(HttpServletRequest request, String email) {
        perAddress(request, "forgot", FORGOT_PER_ADDRESS, FORGOT_WINDOW);
        return limiter.tryAcquire("forgot-email:" + normalize(email), FORGOT_PER_EMAIL, FORGOT_WINDOW).isEmpty();
    }

    public void beforeResetPassword(HttpServletRequest request) {
        perAddress(request, "reset", RESET_PER_ADDRESS, RESET_WINDOW);
    }

    // The AI-backed features, per signed-in member.
    public void beforeAiRequest(String memberEmail) {
        OptionalLong wait = limiter.tryAcquire("ai:" + normalize(memberEmail), AI_PER_MEMBER, AI_WINDOW);
        if (wait.isPresent()) {
            throw new TooManyRequestsException(wait.getAsLong());
        }
    }

    static String normalize(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    private static String failuresKey(String email) {
        return "login-fail:" + normalize(email);
    }

    // An address that is still private after reading X-Forwarded-For is a proxy's, shared by many
    // people: then only the per-email limits apply rather than one limit for everybody.
    private void perAddress(HttpServletRequest request, String action, int limit, Duration window) {
        String address = ClientAddress.of(request);
        reportRoute(request, address);
        if (address == null || ClientAddress.isInternal(address)) {
            return;
        }
        OptionalLong wait = limiter.tryAcquire(action + ":" + address, limit, window);
        if (wait.isPresent()) {
            throw new TooManyRequestsException(wait.getAsLong());
        }
    }

    // Once per start, without any address: how the limits see clients.
    private void reportRoute(HttpServletRequest request, String address) {
        String remote = request.getRemoteAddr();
        if (remote == null || ClientAddress.isLoopback(remote) || !reportedRoute.compareAndSet(false, true)) {
            return;
        }
        if (address == null || ClientAddress.isInternal(address)) {
            log.warn("Rate limits: no client address behind the proxy (no usable X-Forwarded-For); only the per-email limits apply");
        } else if (!address.equals(remote)) {
            log.info("Rate limits: requests arrive through a private proxy hop; the client address is read from X-Forwarded-For");
        } else {
            log.info("Rate limits: the client address is the connection's own address");
        }
    }
}
