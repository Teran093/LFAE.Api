package com.lfae.api.exceptions;

import org.jspecify.annotations.NonNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /** Captures operational exceptions from the application (ResourceNotFoundException, etc.) */
    @ExceptionHandler(AppException.class)
    public ProblemDetail handleAppException(AppException ex) {
        log.warn("Operational error: [{}] - {}", ex.getErrorCode(), ex.getMessage());

        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(ex.getStatus(), ex.getMessage());
        problemDetail.setTitle(ex.getErrorCode());
        problemDetail.setProperty("timestamp", Instant.now());
        problemDetail.setProperty("code", ex.getErrorCode());
        return problemDetail;
    }

    /** DB constraint violations that slipped past the business checks (races, future FKs...). */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ProblemDetail handleDataIntegrity(DataIntegrityViolationException ex) {
        log.warn("Data integrity violation: {}", ex.getMostSpecificCause().getMessage());

        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(
                HttpStatus.CONFLICT, "The operation violates a data integrity constraint."
        );
        problemDetail.setTitle("DATA_INTEGRITY_VIOLATION");
        problemDetail.setProperty("timestamp", Instant.now());
        problemDetail.setProperty("code", "DATA_INTEGRITY_VIOLATION");
        return problemDetail;
    }

    /**
     * No session, or not a valid one: 401. SecurityConfig sends the filter chain's rejections here too,
     * so they get the same shape. It never says why, so it gives no hints to strangers.
     */
    @ExceptionHandler(AuthenticationException.class)
    public ProblemDetail handleAuthentication(AuthenticationException ex) {
        // The type, not the message: messages can carry tokens (e.g. the CSRF one)
        log.warn("Unauthenticated request: {}", ex.getClass().getSimpleName());

        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(
                HttpStatus.UNAUTHORIZED, "You need to sign in."
        );
        problemDetail.setTitle("UNAUTHORIZED");
        problemDetail.setProperty("timestamp", Instant.now());
        problemDetail.setProperty("code", "UNAUTHORIZED");
        return problemDetail;
    }

    /**
     * A write without a valid XSRF-TOKEN (missing, or stale after the session changed): 403 with its
     * own code, so the client can tell it from a role that doesn't allow the action and simply retry.
     * More specific than AccessDeniedException (CsrfException extends it), so Spring picks this one.
     */
    @ExceptionHandler(CsrfException.class)
    public ProblemDetail handleCsrf(CsrfException ex) {
        // The type, not the message: InvalidCsrfTokenException's message holds the token it received
        log.warn("Request with a missing or invalid CSRF token: {}", ex.getClass().getSimpleName());

        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(
                HttpStatus.FORBIDDEN, "The page's security token is missing or out of date. Reload and try again."
        );
        problemDetail.setTitle("CSRF_TOKEN_INVALID");
        problemDetail.setProperty("timestamp", Instant.now());
        problemDetail.setProperty("code", "CSRF_TOKEN_INVALID");
        return problemDetail;
    }

    /** Signed in, but the role doesn't allow it: 403. It never says which role is missing. */
    @ExceptionHandler(AccessDeniedException.class)
    public ProblemDetail handleAccessDenied(AccessDeniedException ex) {
        // The type, not the message: InvalidCsrfTokenException's message holds the token it received
        log.warn("Forbidden request: {}", ex.getClass().getSimpleName());

        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(
                HttpStatus.FORBIDDEN, "You don't have permission to do this."
        );
        problemDetail.setTitle("ACCESS_DENIED");
        problemDetail.setProperty("timestamp", Instant.now());
        problemDetail.setProperty("code", "ACCESS_DENIED");
        return problemDetail;
    }

    /** Captures any other non-controlled exception (Bugs, NullPointes, etc) */
    @ExceptionHandler(Exception.class)
    public ProblemDetail handlerUnexpectedException(Exception ex) {
        log.error("Unexpected internal error: ", ex);

        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(
                HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected server error occurred."
        );
        problemDetail.setTitle("INTERNAL_SERVER_ERROR");
        problemDetail.setProperty("timestamp", Instant.now());
        problemDetail.setProperty("code", "INTERNAL_SERVER_ERROR");
        return problemDetail;
    }

    /** Bean Validation errors (@Valid on @RequestBody). Overrides the Spring default. */
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex, @NonNull HttpHeaders headers,
            @NonNull HttpStatusCode status, @NonNull WebRequest request) {
        log.warn("Validation exception in request payload: {}", ex.getBindingResult().getObjectName());

        Map<String, String> fieldErrors = new LinkedHashMap<>();
        ex.getBindingResult().getFieldErrors().forEach(err ->
                fieldErrors.putIfAbsent(err.getField(), err.getDefaultMessage())
        );

        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_REQUEST, "Validation failed for request"
        );
        problemDetail.setTitle("VALIDATION_ERROR");
        problemDetail.setProperty("timestamp", Instant.now());
        problemDetail.setProperty("code", "VALIDATION_ERROR");
        problemDetail.setProperty("fieldErrors", fieldErrors);
        return ResponseEntity.status(status).headers(headers).body(problemDetail);
    }

    /**
     * An upload over spring.servlet.multipart's limits: 413 with its own code. Only photos are
     * uploaded, so the message can say so; the limit itself is checked by Spring before any controller.
     */
    @Override
    protected ResponseEntity<Object> handleMaxUploadSizeExceededException(
            MaxUploadSizeExceededException ex, @NonNull HttpHeaders headers,
            @NonNull HttpStatusCode status, @NonNull WebRequest request) {
        log.warn("Upload over the size limit");

        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(
                HttpStatus.CONTENT_TOO_LARGE, "The photo is larger than 2 MB."
        );
        problemDetail.setTitle("IMAGE_TOO_LARGE");
        problemDetail.setProperty("timestamp", Instant.now());
        problemDetail.setProperty("code", "IMAGE_TOO_LARGE");
        return ResponseEntity.status(HttpStatus.CONTENT_TOO_LARGE).headers(headers).body(problemDetail);
    }

    /** Adds timestamp/code to the rest of Spring MVC errors (400 malformed JSON, 405, 415...). */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            @NonNull Exception ex, Object body, @NonNull HttpHeaders headers,
            @NonNull HttpStatusCode statusCode, @NonNull WebRequest request) {
        ResponseEntity<Object> response = super.handleExceptionInternal(ex, body, headers, statusCode, request);
        if (response != null && response.getBody() instanceof ProblemDetail pd) {
            HttpStatus resolved = HttpStatus.resolve(statusCode.value());
            pd.setProperty("timestamp", Instant.now());
            pd.setProperty("code", resolved != null ? resolved.name() : "ERROR");
        }
        return response;
    }
}
