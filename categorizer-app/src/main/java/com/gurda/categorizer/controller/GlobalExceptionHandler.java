package com.gurda.categorizer.controller;

import com.gurda.categorizer.api.error.ErrorCode;
import com.gurda.categorizer.exception.CategorizerException;

import static com.gurda.categorizer.api.error.ErrorCode.INTERNAL_ERROR;
import static com.gurda.categorizer.api.error.ErrorCode.INVALID_INPUT;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MissingServletRequestParameterException;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.springframework.http.HttpStatus.*;

@RestControllerAdvice
class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /**
     * Exhaustive switch — no default branch so the compiler enforces that every
     * {@link ErrorCode} variant is mapped. Adding a new code without a case here
     * is a compile error, not a silent runtime fallback.
     */
    private static HttpStatus toHttpStatus(ErrorCode code) {
        return switch (code) {
            case INVALID_INPUT,
                 CURRENCY_MISMATCH       -> BAD_REQUEST;
            case INSUFFICIENT_FUNDS      -> PAYMENT_REQUIRED;
            case USER_NOT_FOUND,
                 CARD_NOT_FOUND,
                 TRANSACTION_NOT_FOUND   -> NOT_FOUND;
            case USER_ALREADY_EXISTS,
                 CARD_BLOCKED,
                 CONCURRENT_MODIFICATION -> CONFLICT;
            case INTERNAL_ERROR          -> INTERNAL_SERVER_ERROR;
            case AI_UNAVAILABLE,
                 CACHE_UNAVAILABLE,
                 DB_UNAVAILABLE          -> SERVICE_UNAVAILABLE;
        };
    }

    @ExceptionHandler(CategorizerException.class)
    ResponseEntity<ProblemDetail> handleCategorizerException(CategorizerException ex) {
        HttpStatus status = toHttpStatus(ex.getErrorCode());
        // Technical message goes to the log only — never to the HTTP response.
        if (status.is5xxServerError()) {
            log.error("Application error [{}]: {}", ex.getErrorCode(), ex.getMessage(), ex);
        } else {
            log.warn("Application error [{}]: {}", ex.getErrorCode(), ex.getMessage());
        }
        String safeMessage = ex.getUserMessage().value();
        ProblemDetail pd = buildProblemDetail(status, ex.getErrorCode(), safeMessage, safeMessage);
        return toResponseEntity(status, pd);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ProblemDetail> handleValidation(MethodArgumentNotValidException ex) {
        String detail = ex.getBindingResult().getFieldErrors().stream()
                .map(fe -> fe.getField() + ": " + fe.getDefaultMessage())
                .collect(Collectors.joining("; "));
        log.warn("Validation failed: {}", detail);

        List<Map<String, String>> violations = ex.getBindingResult().getFieldErrors().stream()
                .map(fe -> Map.of("field", fe.getField(), "message", String.valueOf(fe.getDefaultMessage())))
                .toList();

        ProblemDetail pd = buildProblemDetail(BAD_REQUEST, INVALID_INPUT, detail, "Request validation failed");
        pd.setProperty("violations", violations);
        return toResponseEntity(BAD_REQUEST, pd);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    ResponseEntity<ProblemDetail> handleConstraintViolation(ConstraintViolationException ex) {
        String detail = ex.getConstraintViolations().stream()
                .map(cv -> cv.getPropertyPath() + ": " + cv.getMessage())
                .collect(Collectors.joining("; "));
        log.warn("Constraint violation: {}", detail);

        List<Map<String, String>> violations = ex.getConstraintViolations().stream()
                .map(cv -> Map.of("field", cv.getPropertyPath().toString(), "message", cv.getMessage()))
                .toList();

        ProblemDetail pd = buildProblemDetail(BAD_REQUEST, INVALID_INPUT, detail, "Request validation failed");
        pd.setProperty("violations", violations);
        return toResponseEntity(BAD_REQUEST, pd);
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ProblemDetail> handleGeneric(Exception ex) {
        log.error("Unexpected error", ex);
        ProblemDetail pd = buildProblemDetail(
                INTERNAL_SERVER_ERROR,
                INTERNAL_ERROR,
                "An unexpected error occurred",
                "Something went wrong. Please try again later.");
        return toResponseEntity(INTERNAL_SERVER_ERROR, pd);
    }

    private static ProblemDetail buildProblemDetail(
            HttpStatus status, ErrorCode errorCode, String detail, String userMessage) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(status, detail);
        pd.setProperty("errorCode",   errorCode.name());
        pd.setProperty("userMessage", userMessage);
        pd.setProperty("timestamp",   Instant.now().toString());
        String requestId = MDC.get("requestId");
        pd.setProperty("requestId",   requestId != null ? requestId : "none");
        return pd;
    }

    private static ResponseEntity<ProblemDetail> toResponseEntity(HttpStatus status, ProblemDetail pd) {
        return ResponseEntity.status(status)
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(pd);
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    ResponseEntity<ProblemDetail> handleMissingParameter(MissingServletRequestParameterException ex) {
        String detail = "Missing required parameter: " + ex.getParameterName();
        log.warn("Missing parameter: {}", ex.getParameterName());
        return toResponseEntity(BAD_REQUEST, buildProblemDetail(
                BAD_REQUEST, INVALID_INPUT, detail, "Missing required parameter"));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ProblemDetail> handleMessageNotReadable(HttpMessageNotReadableException ex) {
        log.warn("Malformed request body: {}", ex.getMessage());
        return toResponseEntity(BAD_REQUEST, buildProblemDetail(
                BAD_REQUEST, INVALID_INPUT, "Malformed JSON request body", "Invalid request body"));
    }
}
