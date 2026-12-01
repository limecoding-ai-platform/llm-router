package com.limecoding.llmrouter.account;

import lombok.Getter;

@Getter
public enum PasswordViolation {
    PASSWORD_REQUIRED("비밀번호를 입력해주세요."),
    LENGTH_OUT_OF_RANGE("비밀번호는 8~20자여야 합니다."),
    LOWERCASE_REQUIRED("영문 소문자를 하나 이상 포함해주세요."),
    UPPERCASE_REQUIRED("영문 대문자를 하나 이상 포함해주세요."),
    DIGIT_REQUIRED("숫자를 하나 이상 포함해주세요."),
    SPECIAL_CHARACTER_REQUIRED("특수문자를 하나 이상을 포함해주세요."),
    INVALID_CHARACTER("영문, 숫자, 특수문자 특수문자만 사용할 수 있습니다.");

    private final String message;

    PasswordViolation(String message) {
        this.message = message;
    }

}
