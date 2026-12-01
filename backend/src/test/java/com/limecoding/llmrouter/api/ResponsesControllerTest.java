package com.limecoding.llmrouter.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.limecoding.llmrouter.core.*;
import com.limecoding.llmrouter.core.model.*;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import java.util.List;
import java.util.function.Consumer;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ResponsesControllerTest {
    private ProviderAdapter adapter() {
        var adapter = mock(ProviderAdapter.class);
        when(adapter.id()).thenReturn("anthropic");
        return adapter;
    }
    private MockMvc mvc(ProviderAdapter adapter) {
        return MockMvcBuilders.standaloneSetup(new ResponsesController(new ProviderRegistry(List.of(adapter))))
                .setControllerAdvice(new LlmApiExceptionHandler()).build();
    }
    @Test void routesJsonAndReturnsResponsesEnvelope() throws Exception {
        var adapter = adapter();
        when(adapter.chat(any())).thenAnswer(call -> {
            ChatRequest request = call.getArgument(0);
            assertThat(request.model()).isEqualTo("test");
            assertThat(request.messages().getFirst().content()).isEqualTo("hello");
            return new ChatResponse("upstream", "test", Message.assistant("ok", null, null, null), FinishReason.STOP, new Usage(1, 2));
        });
        mvc(adapter).perform(post("/v1/responses").contentType(MediaType.APPLICATION_JSON)
                .content("{\"model\":\"anthropic/test\",\"input\":\"hello\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.object").value("response"))
                .andExpect(jsonPath("$.model").value("anthropic/test"))
                .andExpect(jsonPath("$.output[0].content[0].text").value("ok"));
    }
    @Test void rejectsBadRequestBeforeCallingProvider() throws Exception {
        var adapter = adapter();
        var mvc = mvc(adapter);
        for (String body : List.of("{}", "{\"model\":\"anthropic/test\",\"input\":1}",
                "{\"model\":\"missing/test\",\"input\":\"x\"}",
                "{\"model\":\"test\",\"input\":\"x\"}",
                "{\"model\":\"anthropic/test\",\"input\":\"x\",\"stream\":true,\"reasoning\":{}}")) {
            mvc.perform(post("/v1/responses").contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.type").value("invalid_request_error"));
        }
        verify(adapter, never()).chat(any());
        verify(adapter, never()).stream(any(), any());
    }
    @Test void returnsNamedSseAndSanitizesStreamFailure() throws Exception {
        for (boolean failure : List.of(false, true)) {
            var adapter = adapter();
            doAnswer(call -> {
                Consumer<StreamEvent> sink = call.getArgument(1);
                sink.accept(new StreamEvent.TextDelta("hello"));
                if (failure) throw new RuntimeException("secret-provider-detail");
                sink.accept(new StreamEvent.Finished(FinishReason.STOP));
                sink.accept(new StreamEvent.UsageReported(new Usage(1, 1)));
                return null;
            }).when(adapter).stream(any(), any());
            var mvc = mvc(adapter);
            var result = mvc.perform(post("/v1/responses").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"model\":\"anthropic/test\",\"input\":\"hi\",\"stream\":true}"))
                    .andExpect(request().asyncStarted()).andReturn();
            result.getAsyncResult(5000);
            var body = mvc.perform(asyncDispatch(result)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            assertThat(body.contains("event:response.output_text.delta")).isTrue();
            assertThat(body.contains(failure ? "event:response.failed" : "event:response.completed")).isTrue();
            assertThat(body.contains("secret-provider-detail")).isFalse();
            assertThat(body.contains("[DONE]")).isFalse();
        }
    }
}
