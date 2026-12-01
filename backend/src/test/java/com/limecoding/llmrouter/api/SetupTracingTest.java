package com.limecoding.llmrouter.api;

import com.limecoding.llmrouter.account.AlreadyInitializedException;
import com.limecoding.llmrouter.account.InitialAccountCommand;
import com.limecoding.llmrouter.account.InitialAccountService;
import com.limecoding.llmrouter.account.PasswordValidationException;
import com.limecoding.llmrouter.account.PasswordViolation;
import io.micrometer.observation.ObservationRegistry;
import io.micrometer.tracing.handler.PropagatingReceiverTracingObservationHandler;
import io.micrometer.tracing.otel.bridge.OtelCurrentTraceContext;
import io.micrometer.tracing.otel.bridge.OtelPropagator;
import io.micrometer.tracing.otel.bridge.OtelTracer;
import io.opentelemetry.api.trace.propagation.W3CTraceContextPropagator;
import io.opentelemetry.context.propagation.ContextPropagators;
import io.opentelemetry.sdk.trace.SdkTracerProvider;
import io.opentelemetry.sdk.trace.samplers.Sampler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.filter.ServerHttpObservationFilter;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** 실제 W3C 전파와 서버 관측 필터를 연결한다. DB를 사용하는 서비스만 대체한다. */
class SetupTracingTest {
    private static final String TRACE_ID = "0123456789abcdef0123456789abcdef";
    private static final String PARENT_ID = "0123456789abcdef";
    private static final String TRACEPARENT = "00-" + TRACE_ID + "-" + PARENT_ID + "-00";

    private SdkTracerProvider provider;
    private OtelTracer tracer;
    private MockMvc mvc;
    private InitialAccountService service;

    @BeforeEach
    void setUp() {
        provider = SdkTracerProvider.builder()
                .setSampler(Sampler.parentBased(Sampler.alwaysOff()))
                .build();
        var otelTracer = provider.get("setup-tracing-test");
        tracer = new OtelTracer(otelTracer, new OtelCurrentTraceContext(), event -> {});
        var propagator = new OtelPropagator(
                ContextPropagators.create(W3CTraceContextPropagator.getInstance()), otelTracer);
        var registry = ObservationRegistry.create();
        registry.observationConfig().observationHandler(
                new PropagatingReceiverTracingObservationHandler<>(tracer, propagator));
        service = mock(InitialAccountService.class);
        mvc = MockMvcBuilders.standaloneSetup(new SetupController(service))
                .setControllerAdvice(new SetupExceptionHandler(tracer))
                .addFilters(new ServerHttpObservationFilter(registry),
                        new TraceResponseFilter(tracer, propagator))
                .build();
    }

    @AfterEach
    void tearDown() {
        provider.close();
    }

    @ParameterizedTest(name = "오류 {0}의 헤더와 본문은 같은 traceId를 사용한다")
    @ValueSource(ints = {400, 409, 422, 500})
    void error_body_uses_same_trace_as_response_header(int status) throws Exception {
        if (status != 400) {
            RuntimeException failure = switch (status) {
                case 409 -> new AlreadyInitializedException();
                case 422 -> new PasswordValidationException(List.of(PasswordViolation.UPPERCASE_REQUIRED));
                default -> new RuntimeException("internal-only");
            };
            doThrow(failure).when(service).initialize(any(InitialAccountCommand.class));
        }

        var result = mvc.perform(post("/api/setup")
                        .header("traceparent", TRACEPARENT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(status == 400 ? "{" : "{\"password\":\"abcdef1!\"}"))
                .andExpect(status().is(status))
                .andExpect(jsonPath("$.traceId").value(TRACE_ID))
                .andReturn();

        assertContinuedTrace(result, "00");
        assertThat(tracer.currentSpan()).isNull();
        if (status == 400) {
            verifyNoInteractions(service);
        }
    }

    @ParameterizedTest(name = "샘플링 플래그 {0}을 유지하고 서버 span을 반환한다")
    @ValueSource(strings = {"00", "01"})
    void success_continues_trace_with_new_server_span(String flags) throws Exception {
        var result = mvc.perform(get("/api/setup")
                        .header("traceparent", "00-" + TRACE_ID + "-" + PARENT_ID + "-" + flags)
                        .header("tracestate", "vendor=opaque"))
                .andExpect(status().isOk())
                .andExpect(header().doesNotExist("tracestate"))
                .andExpect(header().doesNotExist("baggage"))
                .andReturn();
        assertContinuedTrace(result, flags);
        assertThat(tracer.currentSpan()).isNull();
    }

    @Test
    void no_content_response_also_has_trace_header() throws Exception {
        var result = mvc.perform(post("/api/setup")
                        .header("traceparent", TRACEPARENT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"Abcdef1!\"}"))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""))
                .andReturn();
        assertContinuedTrace(result, "00");
    }

    @ParameterizedTest(name = "누락되거나 잘못된 헤더는 새 trace를 만든다: {0}")
    @NullAndEmptySource
    @ValueSource(strings = {"invalid", "00-00000000000000000000000000000000-0123456789abcdef-00",
            "00-0123456789abcdef0123456789abcdef-0000000000000000-00"})
    void missing_or_invalid_header_starts_new_trace(String incoming) throws Exception {
        var request = get("/api/setup");
        if (incoming != null) {
            request.header("traceparent", incoming);
        }
        var result = mvc.perform(request).andExpect(status().isOk()).andReturn();
        String header = result.getResponse().getHeader("traceparent");
        assertThat(header).matches("00-[0-9a-f]{32}-[0-9a-f]{16}-[0-9a-f]{2}");
        assertThat(Integer.parseInt(header.split("-")[3], 16) & 1).isZero();
        assertThat(header.split("-")[1]).isNotEqualTo(TRACE_ID).isNotEqualTo("0".repeat(32));
        assertThat(header.split("-")[2]).isNotEqualTo("0".repeat(16));
        assertThat(tracer.currentSpan()).isNull();
    }

    @Test
    void next_request_does_not_reuse_previous_trace() throws Exception {
        mvc.perform(get("/api/setup").header("traceparent", TRACEPARENT))
                .andExpect(status().isOk());
        var result = mvc.perform(get("/api/setup")).andExpect(status().isOk()).andReturn();
        assertThat(result.getResponse().getHeader("traceparent").split("-")[1])
                .isNotEqualTo(TRACE_ID);
        assertThat(tracer.currentSpan()).isNull();
    }

    private void assertContinuedTrace(MvcResult result, String flags) {
        String header = result.getResponse().getHeader("traceparent");
        assertThat(header).matches("00-" + TRACE_ID + "-[0-9a-f]{16}-" + flags);
        assertThat(header.split("-")[2]).isNotEqualTo(PARENT_ID).isNotEqualTo("0".repeat(16));
    }
}
