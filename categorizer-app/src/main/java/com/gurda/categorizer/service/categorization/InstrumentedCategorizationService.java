package com.gurda.categorizer.service.categorization;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;

/**
 * Decorator that wraps {@link DefaultCategorizationService} with a timer whose
 * {@code outcome} tag reflects the categorization strategy used:
 * {@code CACHE}, {@code AI}, or {@code FALLBACK}.
 * <p>
 * Uses a dedicated metric ({@code categorization.invocations}) rather than
 * {@code service.invocations} because the outcome semantics differ — there is no
 * binary success/error axis here; the "outcome" is the resolution strategy.
 */
@Service
@Primary
@RequiredArgsConstructor
class InstrumentedCategorizationService implements CategorizationService {

    private static final String METRIC = "categorization.invocations";

    @Qualifier("defaultCategorizationService")
    private final CategorizationService delegate;
    private final MeterRegistry meterRegistry;

    @Override
    public CategorizationResult categorize(String merchantName) {
        Timer.Sample sample = Timer.start(meterRegistry);
        String outcome = "FALLBACK";
        try {
            CategorizationResult result = delegate.categorize(merchantName);
            outcome = result.source().name();
            return result;
        } catch (RuntimeException e) {
            outcome = "error";
            throw e;
        } finally {
            sample.stop(Timer.builder(METRIC)
                    .tag("outcome", outcome)
                    .register(meterRegistry));
        }
    }
}
