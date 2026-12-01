package com.limecoding.llmrouter.account;

import lombok.Getter;

import java.util.List;

@Getter
public class PasswordValidationException extends RuntimeException {

    private final List<PasswordViolation> violations;

    public PasswordValidationException(
            List<PasswordViolation> violations
    ) {
        super("비밀번호가 요구 조건을 충족하지 않습니다.");
        this.violations = List.copyOf(violations);
    }

}
