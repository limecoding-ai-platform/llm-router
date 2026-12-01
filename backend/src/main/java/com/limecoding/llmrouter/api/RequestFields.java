package com.limecoding.llmrouter.api;

import tools.jackson.databind.JsonNode;
import java.util.Set;

final class RequestFields {
    private RequestFields() {}
    static void allow(JsonNode body, String... names) {
        if (body == null || !body.isObject()) throw invalid();
        var allowed = Set.of(names);
        body.properties().forEach(entry -> {
            if (!allowed.contains(entry.getKey())) throw invalid();
        });
    }
    static String text(JsonNode body, String name) {
        var value = body.get(name);
        if (value == null || value.isNull()) return null;
        if (!value.isString()) throw invalid();
        return value.asString();
    }
    private static ManagementException invalid() {
        return new ManagementException(400, "invalid-request", "요청 필드와 JSON 형식을 확인해주세요.");
    }
}
