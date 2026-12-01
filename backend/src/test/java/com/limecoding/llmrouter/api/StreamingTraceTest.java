package com.limecoding.llmrouter.api;

import com.limecoding.llmrouter.core.*;
import com.limecoding.llmrouter.core.model.*;
import io.opentelemetry.sdk.trace.SdkTracerProvider;
import io.opentelemetry.context.Context;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.MDC;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

class StreamingTraceTest {
    @ParameterizedTest
    @ValueSource(strings = {"responses", "chat/completions"})
    void virtual_thread_keeps_request_trace_and_log_context(String endpoint) throws Exception {
        try (var provider = SdkTracerProvider.builder().build()) {
            var span = provider.get("test").spanBuilder("request").startSpan();
            var observed = new AtomicReference<String>();
            var logTrace = new AtomicReference<String>();
            var done = new CountDownLatch(1);
            var adapter = mock(ProviderAdapter.class);
            when(adapter.id()).thenReturn("test");
            doAnswer(call -> {
                observed.set(io.opentelemetry.api.trace.Span.current().getSpanContext().getTraceId());
                logTrace.set(MDC.get("traceId"));
                Consumer<StreamEvent> sink = call.getArgument(1);
                sink.accept(new StreamEvent.TextDelta("ok"));
                sink.accept(new StreamEvent.Finished(FinishReason.STOP));
                done.countDown();
                return null;
            }).when(adapter).stream(any(), any());
            var registry = new ProviderRegistry(List.of(adapter));
            var mvc = MockMvcBuilders.standaloneSetup(new ResponsesController(registry), new ChatCompletionsController(registry)).build();
            String body = endpoint.equals("responses")
                    ? "{\"model\":\"test/model\",\"input\":\"hello\",\"stream\":true}"
                    : "{\"model\":\"test/model\",\"messages\":[{\"role\":\"user\",\"content\":\"hello\"}],\"stream\":true}";
            try (var scope = Context.current().with(span).makeCurrent()) {
                MDC.put("traceId", span.getSpanContext().getTraceId());
                mvc.perform(post("/v1/" + endpoint).contentType(MediaType.APPLICATION_JSON).content(body));
            } finally { MDC.clear(); span.end(); }
            assertThat(done.await(5, TimeUnit.SECONDS)).isTrue();
            assertThat(observed.get()).isEqualTo(span.getSpanContext().getTraceId());
            assertThat(logTrace.get()).isEqualTo(span.getSpanContext().getTraceId());
            assertThat(io.opentelemetry.api.trace.Span.current().getSpanContext().isValid()).isFalse();
            assertThat(MDC.get("traceId")).isNull();
        }
    }
}
