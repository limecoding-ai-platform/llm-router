package com.limecoding.llmrouter.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.limecoding.llmrouter.api.responses.ResponsesStream;
import com.limecoding.llmrouter.api.responses.ResponsesMapper;
import com.limecoding.llmrouter.core.model.*;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;
import java.util.*;

class ResponsesStreamTest {
    private final JsonMapper json = JsonMapper.builder().build();

    @Test void accumulatesInterleavedTextToolsAndLateUsageWithStableIds() {
        List<Map<String, Object>> events = new ArrayList<>();
        var stream = new ResponsesStream("openai/test", events::add);
        stream.accept(new StreamEvent.TextDelta("Hel"));
        stream.accept(tool(0, "c1", "weather", "{"));
        stream.accept(tool(1, "c2", "weather", "{}"));
        stream.accept(new StreamEvent.TextDelta("lo"));
        stream.accept(tool(0, null, null, "}"));
        stream.accept(new StreamEvent.Finished(FinishReason.TOOL_CALLS));
        assertThat(events.stream().anyMatch(e -> e.get("type").equals("response.completed"))).isFalse();
        stream.accept(new StreamEvent.UsageReported(new Usage(10, 5), 2, 3));
        stream.complete();
        for (int i = 0; i < events.size(); i++) assertThat(events.get(i).get("sequence_number")).isEqualTo(i);
        assertThat(events.getFirst().get("type")).isEqualTo("response.created");
        var last = json.valueToTree(events.getLast());
        assertThat(last.path("type").asText()).isEqualTo("response.completed");
        assertThat(last.at("/response/output/0/content/0/text").asText()).isEqualTo("Hello");
        assertThat(last.at("/response/output/1/arguments").asText()).isEqualTo("{}");
        assertThat(last.at("/response/output/2/call_id").asText()).isEqualTo("c2");
        assertThat(last.at("/response/usage/input_tokens_details/cached_tokens").asInt()).isEqualTo(2);
        assertThat(last.at("/response/usage/output_tokens_details/reasoning_tokens").asInt()).isEqualTo(3);
        var added = events.stream().filter(e -> e.get("type").equals("response.output_item.added")).toList();
        for (var event : added) {
            var tree = json.valueToTree(event);
            int index = tree.path("output_index").asInt();
            assertThat(last.at("/response/output/" + index + "/id")).isEqualTo(tree.at("/item/id"));
        }
    }

    @Test void handlesRefusalAndIncompleteTermination() {
        List<Map<String, Object>> events = new ArrayList<>();
        var stream = new ResponsesStream("test", events::add);
        stream.accept(new StreamEvent.RefusalDelta(0, "Cannot help"));
        stream.accept(new StreamEvent.Finished(FinishReason.CONTENT_FILTER));
        stream.complete();
        var last = json.valueToTree(events.getLast());
        assertThat(last.path("type").asText()).isEqualTo("response.incomplete");
        assertThat(last.at("/response/output/0/content/0/refusal").asText()).isEqualTo("Cannot help");
        assertThat(last.at("/response/incomplete_details/reason").asText()).isEqualTo("content_filter");
    }

    @Test void failsTruncatedStreamAndDoesNotCompleteTwice() {
        List<Map<String, Object>> events = new ArrayList<>();
        var stream = new ResponsesStream("test", events::add);
        stream.accept(new StreamEvent.TextDelta("partial"));
        stream.complete();
        assertThat(events.getLast().get("type")).isEqualTo("response.failed");
        int size = events.size();
        stream.fail();
        stream.complete();
        assertThat(events.size()).isEqualTo(size);
        assertThat(events.stream().anyMatch(e -> e.get("type").equals("response.completed"))).isFalse();
    }

    @Test void emitsLengthIncompleteAndRejectsMissingToolIdentity() {
        List<Map<String, Object>> events = new ArrayList<>();
        var stream = new ResponsesStream("test", events::add);
        stream.accept(tool(0, null, null, "{}"));
        stream.accept(new StreamEvent.Finished(FinishReason.TOOL_CALLS));
        stream.complete();
        assertThat(events.getLast().get("type")).isEqualTo("response.failed");
        events.clear();
        stream = new ResponsesStream("test", events::add);
        stream.accept(new StreamEvent.TextDelta("partial"));
        stream.accept(new StreamEvent.Finished(FinishReason.LENGTH));
        stream.complete();
        assertThat(events.getLast().get("type")).isEqualTo("response.incomplete");
    }

    private StreamEvent.ToolCallDelta tool(int index, String id, String name, String args) {
        return new StreamEvent.ToolCallDelta(0, List.of(new StreamEvent.ToolCall(index, id, "function",
                new StreamEvent.FunctionDelta(name, args))));
    }

    @Test void toolFirstOutputCanBeReplayedWithItsResult() {
        List<Map<String, Object>> events = new ArrayList<>();
        var stream = new ResponsesStream("test", events::add);
        stream.accept(tool(0, "c1", "weather", "{}"));
        stream.accept(new StreamEvent.TextDelta("Checking weather"));
        stream.accept(new StreamEvent.Finished(FinishReason.TOOL_CALLS));
        stream.complete();
        var body = json.createObjectNode();
        var input = body.putArray("input");
        input.addObject().put("role", "user").put("content", "weather?");
        for (var item : json.valueToTree(events.getLast()).at("/response/output")) input.add(item);
        input.addObject().put("type", "function_call_output").put("call_id", "c1").put("output", "sunny");
        var domain = new ResponsesMapper().toDomain(body, "test");
        assertThat(domain.messages().size()).isEqualTo(3);
        assertThat(domain.messages().get(1).content()).isEqualTo("Checking weather");
        assertThat(domain.messages().get(1).toolCalls().getFirst().id()).isEqualTo("c1");
        assertThat(domain.messages().getLast().toolCallId()).isEqualTo("c1");
    }
}
