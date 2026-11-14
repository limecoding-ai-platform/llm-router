package com.limecoding.llmrouter.account;

import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class InitialAccountServiceFailureTest {
    @Test
    @DisplayName("미완료 조회 직후 다른 요청이 마스터를 생성하면 저장 충돌을 초기 설정 완료 오류로 전달한다")
    void master_created_after_precheck_is_reported_as_already_initialized() {
        // Given: 동시 실행 순서에 의존하지 않고 조회 이후 충돌 분기를 확인한다.
        AccountRepository repository = mock(AccountRepository.class);
        when(repository.existsByRole(AccountRole.MASTER)).thenReturn(false);
        var conflict = new DataIntegrityViolationException("중복 마스터",
                new ConstraintViolationException("중복 마스터", new SQLException("중복", "23505"),
                        "unique_accounts_single_master"));
        when(repository.saveAndFlush(any(Account.class))).thenThrow(conflict);
        var service = new InitialAccountService(repository);
        var command = new InitialAccountCommand("master-hash");

        // When & Then
        assertThatThrownBy(() -> service.initialize(command))
                .isInstanceOf(AlreadyInitializedException.class)
                .hasCause(conflict);
    }

    @Test
    @DisplayName("마스터 저장이 다른 데이터 제약으로 실패하면 초기 설정 완료 오류로 바꾸지 않는다")
    void unrelated_constraint_failure_preserves_original_error() {
        // Given
        AccountRepository repository = mock(AccountRepository.class);
        var failure = new DataIntegrityViolationException("다른 제약 위반",
                new ConstraintViolationException("다른 제약", new SQLException("검증 실패", "23514"),
                        "check_accounts_password_hash_not_blank"));
        when(repository.saveAndFlush(any(Account.class))).thenThrow(failure);
        var service = new InitialAccountService(repository);
        var command = new InitialAccountCommand("master-hash");

        // When & Then
        assertThatThrownBy(() -> service.initialize(command)).isSameAs(failure);
    }
}
