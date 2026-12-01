package com.limecoding.llmrouter.account;

import com.limecoding.llmrouter.api.ManagementException;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.Locale;
import java.util.Optional;

@Service
public class ConsoleAccountService {
    private final AccountRepository accounts;
    private final PasswordEncoder encoder;
    private final PasswordValidator validator;
    private final String dummyHash;
    public ConsoleAccountService(AccountRepository accounts, PasswordEncoder encoder, PasswordValidator validator) {
        this.accounts = accounts;
        this.encoder = encoder;
        this.validator = validator;
        this.dummyHash = encoder.encode(java.util.UUID.randomUUID().toString());
    }

    @Transactional
    public AccountView login(boolean master, String email, String password) {
        String normalized = normalizeEmail(email);
        Optional<Account> account = master ? accounts.findByRole(AccountRole.MASTER)
                : validEmail(normalized) ? accounts.findByEmail(normalized) : Optional.empty();
        String supplied = password == null || password.length() > 1024 ? "" : password;
        boolean matches = encoder.matches(supplied, account.map(Account::getPasswordHash).orElse(dummyHash));
        if (!matches || account.isEmpty() || account.get().getStatus() != AccountStatus.ACTIVE
                || account.get().getRole() != (master ? AccountRole.MASTER : AccountRole.ADMIN)) {
            throw new ManagementException(401, "invalid-credentials", "로그인 정보를 확인해주세요.");
        }
        account.get().recordLogin();
        return AccountView.from(account.get());
    }

    @Transactional(readOnly = true)
    public AccountView current(long id) {
        var account = accounts.findById(id).filter(a -> a.getStatus() == AccountStatus.ACTIVE)
                .orElseThrow(() -> new ManagementException(401, "authentication-required", "다시 로그인해주세요."));
        return AccountView.from(account);
    }

    @PreAuthorize("hasRole('MASTER')")
    @Transactional
    public AccountView createAdmin(String email, String displayName, String password) {
        String normalized = normalizeEmail(email);
        if (!validEmail(normalized))
            throw new ManagementException(422, "validation-failed", "올바른 이메일을 입력해주세요.");
        if (displayName == null || displayName.isBlank() || displayName.strip().length() > 100
                || displayName.codePoints().anyMatch(Character::isISOControl))
            throw new ManagementException(422, "validation-failed", "표시 이름은 1~100자로 입력해주세요.");
        var violations = validator.validate(password);
        if (!violations.isEmpty()) throw new PasswordValidationException(violations);
        if (accounts.existsByEmail(normalized)) throw duplicateEmail();
        var admin = Account.createAdmin(normalized, encoder.encode(password), displayName.strip());
        try {
            return AccountView.from(accounts.saveAndFlush(admin));
        } catch (DataIntegrityViolationException exception) {
            for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
                if (cause instanceof ConstraintViolationException violation
                        && "23505".equals(violation.getSQLState())
                        && "accounts_email_key".equals(violation.getConstraintName())) throw duplicateEmail();
            }
            throw exception;
        }
    }

    private ManagementException duplicateEmail() {
        return new ManagementException(409, "email-already-exists", "이미 사용 중인 이메일입니다.");
    }
    private String normalizeEmail(String email) {
        return email == null ? "" : email.strip().toLowerCase(Locale.ROOT);
    }
    private boolean validEmail(String email) {
        return email.length() <= 254 && !email.codePoints().anyMatch(Character::isISOControl)
                && email.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+");
    }
}
