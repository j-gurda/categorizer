package com.gurda.categorizer.service.instrumentation;

import java.util.function.Supplier;

import org.springframework.stereotype.Component;

import com.gurda.categorizer.api.error.ErrorCode;
import com.gurda.categorizer.exception.CategorizerException;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import lombok.RequiredArgsConstructor;

/**
 * Shared instrumentation helper for service-layer decorators.
 * <p>
 * Records every call under {@code service.invocations} with tags:
 * <ul>
 *   <li>{@code service}   — caller-supplied name, e.g. "UserService"</li>
 *   <li>{@code method}    — method name, e.g. "createUser"</li>
 *   <li>{@code outcome}   — "success" or "error"</li>
 *   <li>{@code errorCode} — "NONE" on success; {@link ErrorCode} name on
 *       {@link CategorizerException}; "INTERNAL_ERROR" on any other exception</li>
 * </ul>
 */
@Component
@RequiredArgsConstructor
public class ServiceTimer {

    private static final String METRIC = "service.invocations";

    private final MeterRegistry meterRegistry;

    public <T> T record(String service, String method, Supplier<T> call) {
        Timer.Sample sample = Timer.start(meterRegistry);
        String outcome = "success";
        String errorCode = "NONE";
        try {
            return call.get();
        } catch (CategorizerException e) {
            outcome = "error";
            errorCode = e.getErrorCode().name();
            throw e;
        } catch (RuntimeException e) {
            outcome = "error";
            errorCode = ErrorCode.INTERNAL_ERROR.name();
            throw e;
        } finally {
            sample.stop(Timer.builder(METRIC)
                    .tag("service", service)
                    .tag("method", method)
                    .tag("outcome", outcome)
                    .tag("errorCode", errorCode)
                    .register(meterRegistry));
        }
    }

    public void record(String service, String method, Runnable call) {
        record(service, method, () -> {
            call.run();
            return null;
        });
    }
}
