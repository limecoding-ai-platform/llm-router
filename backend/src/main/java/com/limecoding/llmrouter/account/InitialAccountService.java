package com.limecoding.llmrouter.account;

import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 최초 MASTER 저장을 담당하는 내부 서비스다.
 * MASTER가 없을 때만 생성하며 초기 설정 코드는 요구하지 않는다.
 * 전달받은 평문 비밀번호를 검증한 뒤 해싱하여 저장한다.
 * ADMIN 생성은 별도 기능이며 초기 설정 완료 조건에 포함하지 않는다.
 */
@Service
public class InitialAccountService {
    private final AccountRepository accountRepository;
    private final PasswordEncoder passwordEncoder;
    private final PasswordValidator passwordValidator;

    public InitialAccountService(
            AccountRepository accountRepository,
            PasswordEncoder passwordEncoder,
            PasswordValidator passwordValidator
    ) {
        this.accountRepository = accountRepository;
        this.passwordEncoder = passwordEncoder;
        this.passwordValidator = passwordValidator;
    }

    @Transactional(readOnly = true)
    public boolean isInitialized() {
        return accountRepository.existsByRole(AccountRole.MASTER);
    }

    @Transactional
    public void initialize(InitialAccountCommand command) {
        // 내부 호출은 별도 readOnly 설정 없이 현재 쓰기 트랜잭션에서 실행된다.
        if (isInitialized()) {
            throw new AlreadyInitializedException();
        }

        String rawPassword = command.masterPassword();

        var violations = passwordValidator.validate(rawPassword);
        if (!violations.isEmpty()) {
            throw new PasswordValidationException(violations);
        }

        String passwordHash = passwordEncoder.encode(rawPassword);
        Account master = Account.createMaster(passwordHash);

        try {
            // 사전 조회 이후 경합은 DB 제약으로 막고, 반환 전에 충돌을 확인한다.
            accountRepository.saveAndFlush(master);
        } catch (DataIntegrityViolationException failure) {
            if (isDuplicateMaster(failure)) {
                throw new AlreadyInitializedException(failure);
            }
            throw failure;
        }
    }

    private boolean isDuplicateMaster(Throwable failure) {
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof ConstraintViolationException violation
                    && "23505".equals(violation.getSQLState())
                    && "unique_accounts_single_master".equals(violation.getConstraintName())) {
                return true;
            }
        }
        return false;
    }
}
