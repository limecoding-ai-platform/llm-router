package com.limecoding.llmrouter.config;

import io.micrometer.tracing.Span;
import io.micrometer.tracing.TraceContext;
import io.micrometer.tracing.otel.bridge.OtelPropagator;
import io.micrometer.tracing.propagation.Propagator;
import io.opentelemetry.api.OpenTelemetry;
import io.opentelemetry.api.trace.propagation.W3CTraceContextPropagator;
import io.opentelemetry.context.propagation.ContextPropagators;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import java.util.List;

@Configuration(proxyBeanMethods = false)
public class TracingConfig {
    @Bean
    Propagator traceparentOnlyPropagator(OpenTelemetry telemetry) {
        var delegate = new OtelPropagator(ContextPropagators.create(W3CTraceContextPropagator.getInstance()),
                telemetry.getTracer("llm-router"));
        return new Propagator() {
            @Override public List<String> fields() { return List.of("traceparent"); }
            @Override public <C> void inject(TraceContext context, C carrier, Setter<C> setter) {
                delegate.inject(context, carrier, (target, key, value) -> {
                    if ("traceparent".equalsIgnoreCase(key)) setter.set(target, key, value);
                });
            }
            @Override public <C> Span.Builder extract(C carrier, Getter<C> getter) {
                return delegate.extract(carrier, getter);
            }
        };
    }
}
