package com.limecoding.llmrouter.account;

public class AlreadyInitializedException extends RuntimeException {
    public AlreadyInitializedException() {
        super("초기 계정 구성이 이미 완료되었습니다.");
    }

    public AlreadyInitializedException(Throwable cause) {
        super("초기 계정 구성이 이미 완료되었습니다.", cause);
    }
}
