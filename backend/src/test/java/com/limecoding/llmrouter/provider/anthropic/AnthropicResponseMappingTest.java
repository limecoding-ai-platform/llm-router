package com.limecoding.llmrouter.provider.anthropic;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.limecoding.llmrouter.core.model.FinishReason;
import com.limecoding.llmrouter.provider.anthropic.wire.AnthropicResponse;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;


class AnthropicResponseMappingTest {
    private final JsonMapper json = JsonMapper.builder().build();
    private final AnthropicMapper mapper = new AnthropicMapper(json);

    @Test
    void preservesMixedTextAndMultipleToolCalls() {
        var response = mapper.toDomain(response("""
                [
                  {"type":"tool_use","id":"call-1","name":"weather",
                   "input":{"city":"서울","options":{"units":["celsius"]}}},
                  {"type":"text","text":"Checking "},
                  {"type":"tool_use","id":"call-2","name":"time","input":{}},
                  {"type":"text","text":"now."}
                ]
                """, "tool_use"));

        assertThat(response.message().content()).isEqualTo("Checking now.");
        var calls = response.message().toolCalls();
        assertThat(calls.size()).isEqualTo(2);
        assertThat(calls.getFirst().id()).isEqualTo("call-1");
        assertThat(calls.getFirst().type()).isEqualTo("function");
        assertThat(calls.getFirst().function().name()).isEqualTo("weather");
        assertThat(json.readTree(calls.getFirst().function().arguments())).isEqualTo(json.readTree("""
                {"city":"서울","options":{"units":["celsius"]}}
                """));
        assertThat(calls.get(1).id()).isEqualTo("call-2");
        assertThat(calls.get(1).function().name()).isEqualTo("time");
        assertThat(calls.get(1).function().arguments()).isEqualTo("{}");
        assertThat(response.finishReason()).isEqualTo(FinishReason.TOOL_CALLS);
    }

    @Test
    void acceptsToolOnlyResponseWithoutText() {
        var response = mapper.toDomain(response("""
                [{"type":"tool_use","id":"call-1","name":"ping","input":{}}]
                """, "tool_use"));
        assertThat(response.message().content()).isNull();
        assertThat(response.message().toolCalls().size()).isEqualTo(1);
    }

    @Test
    void preservesTextOnlyResponseAndMetadata() {
        var response = mapper.toDomain(response("""
                [{"type":"text","text":"Hello"},{"type":"text","text":" world"}]
                """, "end_turn"));
        assertThat(response.message().content()).isEqualTo("Hello world");
        assertThat(response.message().toolCalls().isEmpty()).isTrue();
        assertThat(response.id()).isEqualTo("msg-1");
        assertThat(response.model()).isEqualTo("test");
        assertThat(response.finishReason()).isEqualTo(FinishReason.STOP);
        assertThat(response.usage().promptTokens()).isEqualTo(10);
        assertThat(response.usage().completionTokens()).isEqualTo(5);
    }

    @Test
    void acceptsEmptyContent() {
        var response = mapper.toDomain(response("[]", "end_turn"));
        assertThat(response.message().content()).isNull();
        assertThat(response.message().toolCalls().isEmpty()).isTrue();
    }

    @Test
    void rejectsToolResultInAssistantResponse() {
        var wire = response("""
                [{"type":"tool_result","tool_use_id":"call-1","content":"done"}]
                """, "end_turn");
        assertThatThrownBy(() -> mapper.toDomain(wire)).isInstanceOf(IllegalArgumentException.class);
    }

    private AnthropicResponse response(String content, String stopReason) {
        return json.readValue("""
                {"id":"msg-1","model":"test","role":"assistant","type":"message",
                 "content":%s,"stop_reason":"%s","usage":{
                 "input_tokens":10,"output_tokens":5,
                 "cache_creation_input_tokens":0,"cache_read_input_tokens":0}}
                """.formatted(content, stopReason), AnthropicResponse.class);
    }
}
