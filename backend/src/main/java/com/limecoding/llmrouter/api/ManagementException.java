package com.limecoding.llmrouter.api;

public class ManagementException extends RuntimeException {
    private final int status;
    private final String type;
    public ManagementException(int status, String type, String detail) {
        super(detail);
        this.status = status;
        this.type = type;
    }
    public int status() { return status; }
    public String type() { return type; }
}
