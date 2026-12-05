package com.copymylife.copymylife.exception;

// Answered as 429 with a Retry-After header (GlobalExceptionHandler).
public class TooManyRequestsException extends RuntimeException {

    private final long retryAfterSeconds;

    public TooManyRequestsException(long retryAfterSeconds) {
        super(messageFor(retryAfterSeconds));
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public long getRetryAfterSeconds() {
        return retryAfterSeconds;
    }

    private static String messageFor(long seconds) {
        if (seconds < 60) {
            return "Too many attempts. Please wait a minute and try again.";
        }
        long minutes = (seconds + 59) / 60;
        return "Too many attempts. Please wait " + minutes + " minute" + (minutes == 1 ? "" : "s") + " and try again.";
    }
}
