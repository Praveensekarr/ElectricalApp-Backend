package com.balajielectricals.store.exception;

import com.balajielectricals.store.dto.ApiError;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.time.Instant;
import java.util.List;

/**
 * Turns every failure into the same JSON body ({@link ApiError}). Extending ResponseEntityExceptionHandler covers
 * the standard MVC errors (bad JSON, wrong method, missing params, 404 for unknown paths, ...).
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    // ---------------------------------------------------------- our own errors

    @ExceptionHandler(ApiException.class)
    ResponseEntity<ApiError> handleApi(ApiException ex, HttpServletRequest request) {
        ResponseEntity.BodyBuilder response = ResponseEntity.status(ex.getStatus());
        if (ex instanceof TooManyRequestsException tooMany) {
            response.header(HttpHeaders.RETRY_AFTER, String.valueOf(tooMany.getRetryAfterSeconds()));
        }
        return response.body(error(ex.getStatus(), ex.getCode(), ex.getMessage(), request.getRequestURI(), null));
    }

    // -------------------------------------------------------------- security

    @ExceptionHandler(AuthenticationException.class)
    ResponseEntity<ApiError> handleAuthentication(AuthenticationException ex, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .header(HttpHeaders.WWW_AUTHENTICATE, "Bearer")
                .body(error(401, "UNAUTHORIZED", "Authentication is required", request.getRequestURI(), null));
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<ApiError> handleAccessDenied(AccessDeniedException ex, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(error(403, "FORBIDDEN", "You do not have permission to do that", request.getRequestURI(), null));
    }

    // ------------------------------------------------------------ persistence

    @ExceptionHandler(OptimisticLockingFailureException.class)
    ResponseEntity<ApiError> handleOptimisticLock(OptimisticLockingFailureException ex, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(error(409, "CONCURRENT_MODIFICATION",
                "This record was changed by someone else. Reload and try again.", request.getRequestURI(), null));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ApiError> handleIntegrity(DataIntegrityViolationException ex, HttpServletRequest request) {
        log.warn("Data integrity violation on {}: {}", request.getRequestURI(), ex.getMostSpecificCause().getMessage());
        return ResponseEntity.status(HttpStatus.CONFLICT).body(error(409, "CONFLICT",
                "The request conflicts with existing data. Please retry.", request.getRequestURI(), null));
    }

    // ------------------------------------------------------------- validation

    @ExceptionHandler(ConstraintViolationException.class)
    ResponseEntity<ApiError> handleConstraintViolation(ConstraintViolationException ex, HttpServletRequest request) {
        List<ApiError.FieldViolation> violations = ex.getConstraintViolations().stream()
                .map(v -> new ApiError.FieldViolation(v.getPropertyPath().toString(), v.getMessage()))
                .toList();
        return ResponseEntity.badRequest().body(error(400, "VALIDATION_FAILED", "Request validation failed",
                request.getRequestURI(), violations));
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
                                                                  HttpHeaders headers, HttpStatusCode status,
                                                                  WebRequest request) {
        List<ApiError.FieldViolation> violations = ex.getBindingResult().getFieldErrors().stream()
                .map(fe -> new ApiError.FieldViolation(fe.getField(), fe.getDefaultMessage()))
                .toList();
        ApiError body = error(400, "VALIDATION_FAILED", "Request validation failed", path(request), violations);
        return ResponseEntity.badRequest().headers(headers).body(body);
    }

    /** Everything ResponseEntityExceptionHandler handles (malformed JSON, 405, 415, 404 ...) ends up here. */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
                                                             HttpStatusCode statusCode, WebRequest request) {
        int status = statusCode.value();
        HttpStatus resolved = HttpStatus.resolve(status);
        String message = switch (status) {
            case 400 -> "The request could not be understood";
            case 404 -> "Resource not found";
            case 405 -> "HTTP method not supported for this endpoint";
            case 415 -> "Unsupported content type";
            default -> resolved != null ? resolved.getReasonPhrase() : "Request failed";
        };
        String code = resolved != null ? resolved.name() : "ERROR";
        return ResponseEntity.status(statusCode).headers(headers).body(error(status, code, message, path(request), null));
    }

    // ----------------------------------------------------------- last resort

    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiError> handleUnexpected(Exception ex, HttpServletRequest request) {
        log.error("Unhandled error on {} {}", request.getMethod(), request.getRequestURI(), ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(error(500, "INTERNAL_ERROR",
                "Something went wrong on our side", request.getRequestURI(), null));
    }

    // ---------------------------------------------------------------- helpers

    private static ApiError error(int status, String code, String message, String path,
                                  List<ApiError.FieldViolation> violations) {
        HttpStatus resolved = HttpStatus.resolve(status);
        return new ApiError(Instant.now(), status, resolved != null ? resolved.getReasonPhrase() : "Error",
                code, message, path, violations);
    }

    private static String path(WebRequest request) {
        return request instanceof ServletWebRequest servletRequest ? servletRequest.getRequest().getRequestURI() : null;
    }
}
