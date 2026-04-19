package com.gurda.categorizer.controller;

import com.gurda.categorizer.api.error.ErrorCode;
import com.gurda.categorizer.exception.CategorizerException;
import com.gurda.categorizer.exception.UserMessage;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Path;
import jakarta.validation.metadata.ConstraintDescriptor;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.slf4j.MDC;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;

import java.lang.reflect.Method;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    // Used only to supply a MethodParameter to MethodArgumentNotValidException.
    @SuppressWarnings("unused")
    private static void stub(Object ignored) {}

    @AfterEach
    void clearMdc() {
        MDC.remove("requestId");
    }

    // ── CategorizerException → HTTP status (exhaustive over all 13 codes) ─────

    static Stream<Arguments> allErrorCodes() {
        return Stream.of(
                Arguments.of(ErrorCode.INVALID_INPUT,           400),
                Arguments.of(ErrorCode.CURRENCY_MISMATCH,       400),
                Arguments.of(ErrorCode.INSUFFICIENT_FUNDS,      402),
                Arguments.of(ErrorCode.USER_NOT_FOUND,          404),
                Arguments.of(ErrorCode.CARD_NOT_FOUND,          404),
                Arguments.of(ErrorCode.TRANSACTION_NOT_FOUND,   404),
                Arguments.of(ErrorCode.USER_ALREADY_EXISTS,     409),
                Arguments.of(ErrorCode.CARD_BLOCKED,            409),
                Arguments.of(ErrorCode.CONCURRENT_MODIFICATION, 409),
                Arguments.of(ErrorCode.INTERNAL_ERROR,          500),
                Arguments.of(ErrorCode.AI_UNAVAILABLE,          503),
                Arguments.of(ErrorCode.CACHE_UNAVAILABLE,       503),
                Arguments.of(ErrorCode.DB_UNAVAILABLE,          503)
        );
    }

    @ParameterizedTest(name = "{0} → HTTP {1}")
    @MethodSource("allErrorCodes")
    void shouldMapToCorrectHttpStatus_whenCategorizerExceptionThrown(ErrorCode code, int expectedStatus) {
        // given
        var ex = new CategorizerException(code, "technical detail that must not leak");

        // when
        ResponseEntity<ProblemDetail> response = handler.handleCategorizerException(ex);

        // then
        assertThat(response.getStatusCode().value()).isEqualTo(expectedStatus);
        assertThat(response.getHeaders().getContentType())
                .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
        ProblemDetail pd = response.getBody();
        assertThat(pd).isNotNull();
        assertThat(pd.getProperties()).containsEntry("errorCode", code.name());
    }

    // ── Technical message must never reach the HTTP response ──────────────────

    @Test
    void shouldNotExposeTechnicalMessage_whenCategorizerExceptionThrown() {
        // given
        var ex = new CategorizerException(
                ErrorCode.USER_NOT_FOUND,
                "SELECT * FROM users WHERE id = 42 returned 0 rows",
                new UserMessage("User not found"));

        // when
        ResponseEntity<ProblemDetail> response = handler.handleCategorizerException(ex);

        // then
        ProblemDetail pd = response.getBody();
        assertThat(pd).isNotNull();
        assertThat(pd.getDetail()).doesNotContain("SELECT", "id = 42", "rows");
        assertThat(String.valueOf(pd.getProperties().get("userMessage")))
                .doesNotContain("SELECT", "id = 42", "rows");
    }

    // ── UserMessage propagation ───────────────────────────────────────────────

    @Test
    void shouldUseExplicitUserMessage_whenUserMessageProvided() {
        // given
        var ex = new CategorizerException(
                ErrorCode.CARD_NOT_FOUND,
                "internal: card row missing",
                new UserMessage("The requested card does not exist"));

        // when
        ResponseEntity<ProblemDetail> response = handler.handleCategorizerException(ex);

        // then
        ProblemDetail pd = response.getBody();
        assertThat(pd).isNotNull();
        assertThat(pd.getDetail()).isEqualTo("The requested card does not exist");
        assertThat(pd.getProperties()).containsEntry("userMessage", "The requested card does not exist");
    }

    @Test
    void shouldDefaultToUnknownError_whenNoUserMessageProvided() {
        // given
        var ex = new CategorizerException(ErrorCode.CARD_BLOCKED, "internal: card status = BLOCKED");

        // when
        ResponseEntity<ProblemDetail> response = handler.handleCategorizerException(ex);

        // then
        ProblemDetail pd = response.getBody();
        assertThat(pd).isNotNull();
        assertThat(pd.getDetail()).isEqualTo("Unknown error occurred");
        assertThat(pd.getProperties()).containsEntry("userMessage", "Unknown error occurred");
    }

    // ── Standard envelope fields ──────────────────────────────────────────────

    @Test
    void shouldIncludeTimestampAndErrorCode_whenCategorizerExceptionThrown() {
        // given
        var ex = new CategorizerException(
                ErrorCode.USER_NOT_FOUND, "not found", new UserMessage("User not found"));

        // when
        ResponseEntity<ProblemDetail> response = handler.handleCategorizerException(ex);

        // then
        ProblemDetail pd = response.getBody();
        assertThat(pd).isNotNull();
        assertThat(pd.getProperties()).containsKey("timestamp");
        assertThat(pd.getProperties()).containsEntry("errorCode", "USER_NOT_FOUND");
    }

    @Test
    void shouldIncludeRequestId_whenMdcContainsRequestId() {
        // given
        MDC.put("requestId", "trace-abc-123");
        var ex = new CategorizerException(
                ErrorCode.USER_NOT_FOUND, "not found", new UserMessage("User not found"));

        // when
        ResponseEntity<ProblemDetail> response = handler.handleCategorizerException(ex);

        // then
        assertThat(response.getBody().getProperties())
                .containsEntry("requestId", "trace-abc-123");
    }

    @Test
    void shouldFallbackToNone_whenRequestIdAbsentFromMdc() {
        // given  (MDC cleared by @AfterEach, so guaranteed absent)
        var ex = new CategorizerException(
                ErrorCode.CARD_NOT_FOUND, "not found", new UserMessage("Card not found"));

        // when
        ResponseEntity<ProblemDetail> response = handler.handleCategorizerException(ex);

        // then
        assertThat(response.getBody().getProperties()).containsEntry("requestId", "none");
    }

    // ── MethodArgumentNotValidException (@RequestBody bean validation) ─────────

    @Test
    void shouldReturn400WithFieldViolations_whenMethodArgumentNotValid() throws NoSuchMethodException {
        // given
        BindingResult bindingResult = new BeanPropertyBindingResult(new Object(), "createReq");
        bindingResult.addError(new FieldError("createReq", "email", "must not be blank"));

        Method stubMethod = GlobalExceptionHandlerTest.class.getDeclaredMethod("stub", Object.class);
        var ex = new MethodArgumentNotValidException(new MethodParameter(stubMethod, 0), bindingResult);

        // when
        ResponseEntity<ProblemDetail> response = handler.handleValidation(ex);

        // then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        ProblemDetail pd = response.getBody();
        assertThat(pd).isNotNull();
        assertThat(pd.getProperties()).containsEntry("errorCode", "INVALID_INPUT");
        assertThat(pd.getProperties()).containsEntry("userMessage", "Request validation failed");

        @SuppressWarnings("unchecked")
        List<Map<String, String>> violations =
                (List<Map<String, String>>) pd.getProperties().get("violations");
        assertThat(violations).hasSize(1);
        assertThat(violations.getFirst()).containsEntry("field", "email");
    }

    // ── ConstraintViolationException (@Validated query/path param constraints) ─

    @Test
    void shouldReturn400WithViolations_whenConstraintViolationException() {
        // given — anonymous impls avoid Mockito byte-buddy issues on Java 26+
        Path path = new Path() {
            @Override public Iterator<Node> iterator() { return Collections.emptyIterator(); }
            @Override public String toString()          { return "page"; }
        };

        ConstraintViolation<?> cv = new ConstraintViolation<>() {
            public String getMessage()                               { return "must be >= 0"; }
            public String getMessageTemplate()                       { return "{Min}"; }
            public Object getRootBean()                              { return null; }
            public Class<Object> getRootBeanClass()                  { return Object.class; }
            public Object getLeafBean()                              { return null; }
            public Object[] getExecutableParameters()                { return null; }
            public Object getExecutableReturnValue()                 { return null; }
            public Path getPropertyPath()                            { return path; }
            public Object getInvalidValue()                          { return -1; }
            public ConstraintDescriptor<?> getConstraintDescriptor() { return null; }
            public <U> U unwrap(Class<U> type)                       { return null; }
        };

        var ex = new ConstraintViolationException("constraint violated", Set.of(cv));

        // when
        ResponseEntity<ProblemDetail> response = handler.handleConstraintViolation(ex);

        // then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        ProblemDetail pd = response.getBody();
        assertThat(pd).isNotNull();
        assertThat(pd.getProperties()).containsEntry("errorCode", "INVALID_INPUT");
        assertThat(pd.getProperties()).containsEntry("userMessage", "Request validation failed");
        assertThat(pd.getProperties()).containsKey("violations");
    }

    // ── Generic / unexpected exception ────────────────────────────────────────

    @Test
    void shouldReturn500WithSafeMessage_whenUnexpectedException() {
        // given
        var ex = new RuntimeException("NullPointerException in SomeService.process() line 42");

        // when
        ResponseEntity<ProblemDetail> response = handler.handleGeneric(ex);

        // then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        ProblemDetail pd = response.getBody();
        assertThat(pd).isNotNull();
        assertThat(pd.getDetail()).isEqualTo("An unexpected error occurred");
        assertThat(pd.getProperties()).containsEntry("errorCode", "INTERNAL_ERROR");
        // raw exception message must not reach the caller
        assertThat(pd.getDetail()).doesNotContain("NullPointerException", "SomeService");
        assertThat(String.valueOf(pd.getProperties().get("userMessage")))
                .doesNotContain("NullPointerException", "SomeService");
    }
}
