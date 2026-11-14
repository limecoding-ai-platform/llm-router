package com.limecoding.llmrouter.provider.anthropic;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.limecoding.llmrouter.core.model.FinishReason;
import com.limecoding.llmrouter.core.model.StreamEvent;
import com.limecoding.llmrouter.core.model.Usage;
import com.limecoding.llmrouter.provider.anthropic.wire.chunk.AnthropicEvent;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Map;

import static com.limecoding.llmrouter.core.model.StreamEvent.*;

class AnthropicStreamMapperTest {
    private final JsonMapper json = JsonMapper.builder().build();
    private final AnthropicStreamMapper mapper = new AnthropicStreamMapper();

    @Test
    void mapsToolsAfterTextWithConsecutiveToolIndicesAndUnparsedArguments() {
        assertThat(event("""
                {"type":"content_block_start","index":0,"content_block":{"type":"text","text":""}}
                """).isEmpty()).isTrue();
        assertThat(event("""
                {"type":"content_block_delta","index":0,"delta":{"type":"text_delta","text":"확인할게요"}}
                """)).isEqualTo(List.of(new TextDelta("확인할게요")));
        assertThat(startTool(1, "tool-a", "weather")).isEqualTo(List.of(call(0, "tool-a", "function", "weather", "")));
        assertThat(arguments(1, "{\"city\":\"서")).isEqualTo(List.of(call(0, null, null, null, "{\"city\":\"서")));
        assertThat(arguments(1, "울\"}")).isEqualTo(List.of(call(0, null, null, null, "울\"}")));
        assertThat(event("{\"type\":\"content_block_stop\",\"index\":1}").isEmpty()).isTrue();
        assertThat(startTool(3, "tool-b", "time")).isEqualTo(List.of(call(1, "tool-b", "function", "time", "")));
        assertThat(arguments(3, "{}")).isEqualTo(List.of(call(1, null, null, null, "{}")));
    }

    @Test
    void preservesFinishReasonAndUsage() {
        assertThat(event("""
                {"type":"message_start","message":{"id":"msg","model":"test","type":"message",
                "role":"assistant","content":[],"usage":{"input_tokens":12,"output_tokens":1}}}
                """).isEmpty()).isTrue();
        assertThat(startTool(0, "tool-a", "weather")).isEqualTo(List.of(call(0, "tool-a", "function", "weather", "")));
        assertThat(event("""
                {"type":"message_delta","delta":{"stop_reason":"tool_use"},"usage":{"output_tokens":20}}
                """)).isEqualTo(List.of(new Finished(FinishReason.TOOL_CALLS), new UsageReported(new Usage(12, 20))));
        assertThat(event("{\"type\":\"message_stop\"}").isEmpty()).isTrue();
        assertThat(event("{\"type\":\"ping\"}").isEmpty()).isTrue();
    }

    @Test
    void rejectsArgumentsWithoutAnActiveToolBlock() {
        assertThatThrownBy(() -> arguments(2, "{}")).isInstanceOf(IllegalArgumentException.class);
        startTool(2, "tool-a", "weather");
        event("{\"type\":\"content_block_stop\",\"index\":2}");
        assertThatThrownBy(() -> arguments(2, "{}")).isInstanceOf(IllegalArgumentException.class);
    }

    private List<StreamEvent> startTool(int index, String id, String name) {
        return event(json.writeValueAsString(Map.of("type", "content_block_start", "index", index,
                "content_block", Map.of("type", "tool_use", "id", id, "name", name, "input", Map.of()))));
    }

    private List<StreamEvent> arguments(int index, String fragment) {
        return event(json.writeValueAsString(Map.of("type", "content_block_delta", "index", index,
                "delta", Map.of("type", "input_json_delta", "partial_json", fragment))));
    }

    private ToolCallDelta call(int index, String id, String type, String name, String arguments) {
        return new ToolCallDelta(0, List.of(new ToolCall(index, id, type, new FunctionDelta(name, arguments))));
    }

    private List<StreamEvent> event(String payload) {
        return mapper.toEvents(json.readValue(payload, AnthropicEvent.class));
    }
}
