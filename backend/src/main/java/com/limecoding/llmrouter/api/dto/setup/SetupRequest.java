package com.limecoding.llmrouter.api.dto.setup;

public record SetupRequest(
        String password
) {

    @Override
    public String toString() {
        return "SetupRequest[password=****]";
    }
}
