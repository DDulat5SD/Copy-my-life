package com.copymylife.copymylife.exception;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.LinkedHashMap;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(UserNotFoundException.class)
    public ResponseEntity<?> handleUserNotFound(UserNotFoundException exception) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("message", exception.getMessage()));
    }


    @ExceptionHandler(InvalidResetTokenException.class)
    public ResponseEntity<?> handleInvalidResetToken(InvalidResetTokenException exception) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("message", exception.getMessage()));
    }

    @ExceptionHandler(ExpiredResetTokenException.class)
    public ResponseEntity<?> handleExpiredResetToken(ExpiredResetTokenException exception) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("message", exception.getMessage()));
    }

    @ExceptionHandler(FileUploadRejectedException.class)
    public ResponseEntity<?> handleFileUploadRejected(FileUploadRejectedException exception) {
        return ResponseEntity.status(exception.getStatus()).body(Map.of("message", exception.getMessage()));
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<?> handleMaxUploadSizeExceeded(MaxUploadSizeExceededException exception) {
        return ResponseEntity.status(HttpStatus.CONTENT_TOO_LARGE).body(Map.of("message", "This image is too large. The maximum size is 5 MB."));
    }

    // US-19: also names the activity of an adapted copy that was refused, counting from 1.
    @ExceptionHandler(AdaptedActivityException.class)
    public ResponseEntity<?> handleAdaptedActivity(AdaptedActivityException exception) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("message", exception.getMessage(), "activity", exception.getActivity()));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<?> handleIllegalArgument(IllegalArgumentException exception) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("message", exception.getMessage()));
    }

    // Sign-in, sign-up, password reset and the AI features: too many tries in a short time.
    @ExceptionHandler(TooManyRequestsException.class)
    public ResponseEntity<?> handleTooManyRequests(TooManyRequestsException exception) {
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, String.valueOf(exception.getRetryAfterSeconds()))
                .body(Map.of("message", exception.getMessage(), "retryAfterSeconds", exception.getRetryAfterSeconds()));
    }

    // A parameter of the wrong form ("?from=bad", "/routines/abc"): said plainly, without the parser's own words.
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<?> handleTypeMismatch(MethodArgumentTypeMismatchException exception) {
        Class<?> type = exception.getRequiredType();
        String message;
        if (type == LocalDate.class) {
            message = "Use a date like 2026-12-31 for " + exception.getName();
        } else if (type == LocalTime.class) {
            message = "Use a time like 07:30 for " + exception.getName();
        } else {
            message = "Check the value of " + exception.getName();
        }
        return ResponseEntity.badRequest().body(Map.of("message", message));
    }

    // QA2-011: a required parameter that was left out ("GET /users/search" without "query") answered
    // 400 with nothing to read. It now names the parameter, like the other 400 answers do.
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<?> handleMissingParameter(MissingServletRequestParameterException exception) {
        return ResponseEntity.badRequest()
                .body(Map.of("message", "Missing required parameter: " + exception.getParameterName()));
    }

    // Controllers without their own handler keep the usual error fields and now also say why.
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<?> handleResponseStatus(ResponseStatusException exception, HttpServletRequest request) {
        HttpStatus status = HttpStatus.resolve(exception.getStatusCode().value());
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("timestamp", Instant.now().toString());
        body.put("status", exception.getStatusCode().value());
        body.put("error", status == null ? "" : status.getReasonPhrase());
        body.put("message", exception.getReason() == null ? "" : exception.getReason());
        body.put("path", request.getRequestURI());
        return ResponseEntity.status(exception.getStatusCode()).headers(exception.getHeaders()).body(body);
    }
}
