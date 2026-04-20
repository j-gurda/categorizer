package com.gurda.categorizer.service.openrouter;

import com.gurda.categorizer.api.error.ErrorCode;
import com.gurda.categorizer.exception.CategorizerException;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

/**
 * Decorator that wraps {@link DefaultOpenRouterClient} with:
 * <ul>
 *   <li>{@code openrouter.invocations} timer — tagged with {@code outcome} ("success" /
 *       "error") and {@code errorCode} (the {@link ErrorCode} name or "INTERNAL_ERROR")</li>
 *   <li>{@code openrouter.tokens} counter — tagged with {@code type} ("input" / "output"),
 *       incremented by the token counts returned in the API response</li>
 * </ul>
 */
@Component
@Primary
@RequiredArgsConstructor
public class InstrumentedOpenRouterClient implements OpenRouterClient {

    private static final String TIMER_METRIC   = "openrouter.invocations";
    private static final String TOKEN_METRIC   = "openrouter.tokens";

    @Qualifier("defaultOpenRouterClient")
    private final OpenRouterClient delegate;
    private final MeterRegistry meterRegistry;

    @Override
    public OpenRouterResponse categorize(String merchantName) {
        Timer.Sample sample = Timer.start(meterRegistry);
        String outcome   = "success";
        String errorCode = "NONE";
        try {
            OpenRouterResponse response = delegate.categorize(merchantName);
            recordTokens(response);
            return response;
        } catch (CategorizerException e) {
            outcome   = "error";
            errorCode = e.getErrorCode().name();
            throw e;
        } catch (RuntimeException e) {
            outcome   = "error";
            errorCode = ErrorCode.INTERNAL_ERROR.name();
            throw e;
        } finally {
            sample.stop(Timer.builder(TIMER_METRIC)
                    .tag("outcome",   outcome)
                    .tag("errorCode", errorCode)
                    .register(meterRegistry));
        }
    }

    private void recordTokens(OpenRouterResponse response) {
        if (response.promptTokens() > 0) {
            Counter.builder(TOKEN_METRIC)
                    .tag("type", "input")
                    .register(meterRegistry)
                    .increment(response.promptTokens());
        }
        if (response.completionTokens() > 0) {
            Counter.builder(TOKEN_METRIC)
                    .tag("type", "output")
                    .register(meterRegistry)
                    .increment(response.completionTokens());
        }
    }
}
