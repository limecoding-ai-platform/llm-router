package com.limecoding.llmrouter.api;

import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import io.micrometer.tracing.propagation.Propagator;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 2)
public class TraceResponseFilter extends OncePerRequestFilter {
    private final Tracer tracer;
    private final Propagator propagator;

    public TraceResponseFilter(Tracer tracer, Propagator propagator) {
        this.tracer = tracer;
        this.propagator = propagator;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        Span span = tracer.currentSpan();

        if (span != null) {
            propagator.inject(
                    span.context(),
                    response,
                    (target, name, value) -> {
                        if ("traceparent".equalsIgnoreCase(name)) {
                            assert target != null;
                            target.setHeader(name, value);
                        }
                    }
            );
        }

        filterChain.doFilter(request, response);
    }
}
