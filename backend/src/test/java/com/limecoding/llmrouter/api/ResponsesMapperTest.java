package com.limecoding.llmrouter.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.limecoding.llmrouter.api.responses.ResponsesMapper;
import com.limecoding.llmrouter.core.model.*;
import com.limecoding.llmrouter.provider.anthropic.AnthropicMapper;
import com.limecoding.llmrouter.provider.openai.OpenAiMapper;
import com.limecoding.llmrouter.provider.openai.MaxTokensParam;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;
import java.util.List;
import java.util.Map;

class ResponsesMapperTest {
    private final JsonMapper json = JsonMapper.builder().build();
    private final ResponsesMapper mapper = new ResponsesMapper();

    @Test void mapsInstructionsAndOptionsThroughBothProviders() {
        var request = mapper.toDomain(json.readTree("""
            {"model":"openai/test","input":"hello","instructions":"Be concise",
             "max_output_tokens":100,"temperature":0.4,"stream":true,"store":false}
            """), "test");
        assertThat(request.messages().getFirst().role().name()).isEqualTo("SYSTEM");
        assertThat(request.messages().getLast().content()).isEqualTo("hello");
        assertThat(request.includeUsage()).isTrue();
        var openai = json.valueToTree(new OpenAiMapper(Map.of("test", MaxTokensParam.MAX_TOKENS)).toWire(request));
        assertThat(openai.at("/messages/0/role").asText()).isEqualTo("system");
        assertThat(openai.path("temperature").asDouble()).isEqualTo(0.4);
        var anthropic = json.valueToTree(new AnthropicMapper(json).toWire(request));
        assertThat(anthropic.path("system").asText()).isEqualTo("Be concise");
        assertThat(anthropic.path("messages").size()).isEqualTo(1);
        assertThat(anthropic.path("temperature").asDouble()).isEqualTo(0.4);
    }

    @Test void mapsParallelCallsAndResults() {
        var request = mapper.toDomain(json.readTree("""
            {"input":[{"role":"user","content":[{"type":"input_text","text":"weather"}]},
              {"type":"function_call","call_id":"c1","name":"weather","arguments":"{}"},
              {"type":"function_call","call_id":"c2","name":"weather","arguments":"{}"},
              {"type":"function_call_output","call_id":"c1","output":"sun"},
              {"type":"function_call_output","call_id":"c2","output":"rain"}],
             "tools":[{"type":"function","name":"weather","parameters":{"type":"object"},"strict":true}],
             "tool_choice":{"type":"function","name":"weather"}}
            """), "test");
        assertThat(request.messages().size()).isEqualTo(4);
        assertThat(request.messages().get(1).toolCalls().size()).isEqualTo(2);
        assertThat(request.messages().get(2).toolCallId()).isEqualTo("c1");
        assertThat(request.messages().get(3).toolCallId()).isEqualTo("c2");
        assertThat(request.toolChoice().at("/function/name").asText()).isEqualTo("weather");
        assertThat(request.tools().getFirst().function().strict()).isTrue();
    }

    @Test void rejectsMalformedAndUnsupportedInputs() {
        for (String body : List.of("{}", "{\"input\":[]}", "{\"input\":[null]}",
                "{\"input\":7}", "{\"input\":\"hi\",\"stream\":\"true\"}",
                "{\"input\":\"hi\",\"max_output_tokens\":1.5}",
                "{\"input\":\"hi\",\"temperature\":3}",
                "{\"input\":\"hi\",\"previous_response_id\":\"resp_1\"}",
                "{\"input\":\"hi\",\"reasoning\":{\"effort\":\"high\"}}",
                "{\"input\":\"hi\",\"store\":true}",
                "{\"input\":\"hi\",\"tools\":[{\"type\":\"web_search\"}]}",
                "{\"input\":[{\"role\":\"user\",\"content\":[{\"type\":\"input_image\",\"image_url\":\"x\"}]}]}",
                "{\"input\":[{\"type\":\"function_call\",\"call_id\":\"a\",\"name\":\"f\",\"arguments\":\"[]\"}]}",
                "{\"input\":[{\"type\":\"function_call_output\",\"call_id\":\"a\",\"output\":\"x\"}]}")) {
            assertThatThrownBy(() -> mapper.toDomain(json.readTree(body), "test")).as("%s", body).isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test void outputsTextToolsUsageAndIncompleteStatus() {
        var chat = new ChatResponse("upstream", "test", Message.assistant("hello", List.of(
            new Message.ToolCall("c1", "function", new Message.FunctionCall("f", "{}"))), null, null),
            FinishReason.LENGTH, new Usage(2, 3));
        var result = json.valueToTree(mapper.response(chat, "openai/test"));
        assertThat(result.path("object").asText()).isEqualTo("response");
        assertThat(result.path("id").asText().startsWith("resp_")).isTrue();
        assertThat(result.path("status").asText()).isEqualTo("incomplete");
        assertThat(result.at("/incomplete_details/reason").asText()).isEqualTo("max_output_tokens");
        assertThat(result.at("/output/0/content/0/text").asText()).isEqualTo("hello");
        assertThat(result.at("/output/1/call_id").asText()).isEqualTo("c1");
        assertThat(result.at("/usage/total_tokens").asInt()).isEqualTo(5);
        assertThat(result.path("store").asBoolean()).isFalse();
    }

    @Test void acceptsItsOwnTextAndRefusalOutputInConversationHistory() {
        for (String refusal : List.of("", "Cannot help")) {
            var response = mapper.response(new ChatResponse("upstream", "test",
                    Message.assistant("hello", null, refusal.isEmpty() ? null : refusal, null),
                    FinishReason.STOP, new Usage(1, 1)), "openai/test");
            var body = json.createObjectNode();
            var input = body.putArray("input");
            input.addObject().put("role", "user").put("content", "hi");
            for (var item : response.output()) input.add(json.valueToTree(item));
            input.addObject().put("role", "user").put("content", "continue");
            var domain = mapper.toDomain(body, "test");
            assertThat(domain.messages().size()).isEqualTo(3);
            assertThat(domain.messages().get(1).content()).isEqualTo("hello");
            assertThat(domain.messages().get(1).refusal()).isEqualTo(refusal.isEmpty() ? null : refusal);
        }
    }

    @Test void preservesRefusalHistoryWhenForwardingToAnthropic() {
        var domain = mapper.toDomain(json.readTree("""
                {"input":[{"role":"user","content":"hi"},
                  {"type":"message","role":"assistant","content":[{"type":"refusal","refusal":"Cannot help"}]},
                  {"role":"user","content":"another question"}]}
                """), "test");
        for (boolean stream : List.of(false, true)) {
            var wire = json.valueToTree(new AnthropicMapper(json).toWire(domain, stream));
            assertThat(wire.at("/messages/1/content/0/text").asText()).isEqualTo("Cannot help");
        }
    }
}
