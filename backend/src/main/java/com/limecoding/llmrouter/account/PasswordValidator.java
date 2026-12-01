package com.limecoding.llmrouter.account;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.function.Predicate;
import java.util.regex.Pattern;

@Component
public class PasswordValidator {

    private static final int MIN_LENGTH = 8;
    private static final int MAX_LENGTH = 20;
    private static final Pattern LOWERCASE = Pattern.compile("[a-z]");
    private static final Pattern UPPERCASE = Pattern.compile("[A-Z]");
    private static final Pattern DIGIT = Pattern.compile("[0-9]");
    private static final Pattern SPECIAL = Pattern.compile("\\p{Punct}");
    private static final Pattern INVALID = Pattern.compile("[^\\p{Alnum}\\p{Punct}]");

    private record Rule(Predicate<String> violated, PasswordViolation violation) {
    }

    // Rule 테이블
    private static final List<Rule> RULES = List.of(
            new Rule(p -> p.length() < MIN_LENGTH || p.length() > MAX_LENGTH, PasswordViolation.LENGTH_OUT_OF_RANGE),
            new Rule(p -> !LOWERCASE.matcher(p).find(), PasswordViolation.LOWERCASE_REQUIRED),
            new Rule(p -> !UPPERCASE.matcher(p).find(), PasswordViolation.UPPERCASE_REQUIRED),
            new Rule(p -> !DIGIT.matcher(p).find(), PasswordViolation.DIGIT_REQUIRED),
            new Rule(p -> !SPECIAL.matcher(p).find(), PasswordViolation.SPECIAL_CHARACTER_REQUIRED),
            new Rule(p -> INVALID.matcher(p).find(), PasswordViolation.INVALID_CHARACTER)
    );

    public List<PasswordViolation> validate(String password) {
        if (password == null || password.isEmpty()) {
            return List.of(PasswordViolation.PASSWORD_REQUIRED);
        }

        return RULES.stream()
                .filter(rule -> rule.violated.test(password))
                .map(Rule::violation)
                .toList();
    }
}
