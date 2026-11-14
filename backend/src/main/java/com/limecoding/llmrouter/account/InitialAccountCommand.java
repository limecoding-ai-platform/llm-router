package com.limecoding.llmrouter.account;

/** 내부 계정 구성용 입력이다. 평문 비밀번호 대신 이미 해싱한 값을 전달한다. */
public record InitialAccountCommand(
        String masterPasswordHash,
        String adminEmail,
        String adminPasswordHash,
        String adminDisplayName
) {
    // 자동 생성되는 record 문자열에 인증정보가 포함되지 않게 한다.
    @Override
    public String toString() {
        return "InitialAccountCommand[redacted]";
    }
}
