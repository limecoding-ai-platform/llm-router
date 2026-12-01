package com.limecoding.llmrouter.account;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.stream.Stream;

import static com.limecoding.llmrouter.account.PasswordViolation.*;
import static org.assertj.core.api.Assertions.assertThat;

class PasswordValidatorTest {

    private final PasswordValidator validator = new PasswordValidator();

    static Stream<Arguments> invalidPasswordCases() {
        return Stream.of(
                // 길이 경계
                Arguments.of("Abcde1!", List.of(LENGTH_OUT_OF_RANGE)),   // 7자
                Arguments.of("Abcdefghijklmnop1!@#$", List.of(LENGTH_OUT_OF_RANGE)),   // 21자

                // 규칙 하나씩만 위반
                Arguments.of("ABCDEFG1!", List.of(LOWERCASE_REQUIRED)),
                Arguments.of("abcdefg1!", List.of(UPPERCASE_REQUIRED)),
                Arguments.of("Abcdefgh!", List.of(DIGIT_REQUIRED)),
                Arguments.of("Abcdefg12", List.of(SPECIAL_CHARACTER_REQUIRED)),
                Arguments.of("Abcd efg1!", List.of(INVALID_CHARACTER)),               // 공백

                // 여러 규칙 동시 위반
                Arguments.of("Abcdefg1가", List.of(SPECIAL_CHARACTER_REQUIRED, INVALID_CHARACTER)),
                Arguments.of("        ", List.of(LOWERCASE_REQUIRED, UPPERCASE_REQUIRED,
                        DIGIT_REQUIRED, SPECIAL_CHARACTER_REQUIRED,
                        INVALID_CHARACTER)),
                Arguments.of("가", List.of(LENGTH_OUT_OF_RANGE, LOWERCASE_REQUIRED,
                        UPPERCASE_REQUIRED, DIGIT_REQUIRED,
                        SPECIAL_CHARACTER_REQUIRED, INVALID_CHARACTER))
        );
    }

    @ParameterizedTest(name = "[{index}] \"{0}\" → {1}")
    @MethodSource("invalidPasswordCases")
    @DisplayName("규칙을 위반한 비밀번호는 위반한 규칙을 모두 반환한다")
    void validate_returns_expected_violations(String password, List<PasswordViolation> expected) {
        // When
        var violations = validator.validate(password);

        // Then
        assertThat(violations).containsExactlyInAnyOrderElementsOf(expected);
    }

    @ParameterizedTest(name = "[{index}] \"{0}\"는 통과")
    @ValueSource(strings = {
            "Abcdef1!",                 // 정확히 8자
            "Abcdefghijklmno1!@#$",     // 정확히 20자
            "aaaaaB1!",                 // 조건별 최소 1개씩, 필수 문자가 뒤에
            "!1Baaaaa",                 // 필수 문자가 앞에
    })
    @DisplayName("모든 규칙을 만족하는 비밀번호는 위반 사항이 없다")
    void valid_passwords_return_no_violations(String password) {
        assertThat(validator.validate(password)).isEmpty();
    }
}