package com.limecoding.llmrouter.account;

import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import com.limecoding.llmrouter.support.PostgresTestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Testcontainers가 준비한 PostgreSQL에서 실제 커밋을 검증한다.
 * 테스트 전체에 @Transactional을 적용하지 않고 작업별 트랜잭션을 생성한다.
 */
@SpringBootTest
@ActiveProfiles("test")
@Import(PostgresTestConfiguration.class)
class AccountConcurrencyTest {
    @Autowired
    private AccountRepository repository;
    @Autowired
    private PlatformTransactionManager transactionManager;
    @BeforeEach
    @AfterEach
    void clearAccounts() {
        // 테스트 전용 DB에서 순차 실행하며, 실제 커밋한 데이터도 정리한다.
        repository.deleteAllInBatch();
    }

    @Test
    @DisplayName("같은 이메일로 관리자와 일반 사용자 계정을 동시에 생성하면 하나만 저장되고 나머지는 이메일 중복으로 거부된다")
    void concurrent_account_creation_with_same_email_commits_only_one_account() throws Exception {
        // Given: 이메일 중복 금지는 역할이 달라도 적용된다.
        String email = "concurrent@example.com";
        String passwordHash = "test-only-password-hash";

        // When
        List<SaveResult> results = saveConcurrently(
                () -> Account.createAdmin(email, passwordHash, "관리자"),
                () -> Account.createUser(email, passwordHash, "사용자"));

        // Then: 별도 연결에서 커밋된 결과를 확인한다.
        assertOneCommitAndOneUniqueViolation(results, "accounts_email_key");
        assertThat(repository.findAll()).singleElement()
                .extracting(Account::getEmail).isEqualTo(email);
    }

    @Test
    @DisplayName("마스터가 없는 상태에서 마스터 계정을 동시에 생성하면 하나만 저장되고 나머지는 마스터 중복으로 거부된다")
    void concurrent_master_creation_without_existing_master_commits_only_one_master() throws Exception {
        // Given: 테스트 시작 전에 계정 데이터를 비운 상태다.
        String passwordHash = "test-only-password-hash";
        assertThat(repository.count()).isZero();

        // When
        List<SaveResult> results = saveConcurrently(
                () -> Account.createMaster(passwordHash),
                () -> Account.createMaster(passwordHash));

        // Then
        assertOneCommitAndOneUniqueViolation(results, "unique_accounts_single_master");
        assertThat(repository.findAll()).singleElement()
                .extracting(Account::getRole).isEqualTo(AccountRole.MASTER);
    }

    private List<SaveResult> saveConcurrently(Supplier<Account> first, Supplier<Account> second)
            throws Exception {
        var ready = new CountDownLatch(2);
        var executor = Executors.newFixedThreadPool(2);
        try {
            var firstResult = executor.submit(saveInIndependentTransaction(first, ready));
            var secondResult = executor.submit(saveInIndependentTransaction(second, ready));
            return List.of(firstResult.get(20, TimeUnit.SECONDS), secondResult.get(20, TimeUnit.SECONDS));
        } finally {
            executor.shutdownNow();
            if (!executor.awaitTermination(15, TimeUnit.SECONDS)) {
                throw new IllegalStateException("동시 저장 작업이 제한 시간 안에 종료되지 않았습니다.");
            }
        }
    }

    private Callable<SaveResult> saveInIndependentTransaction(Supplier<Account> factory, CountDownLatch ready) {
        return () -> {
            var transaction = new TransactionTemplate(transactionManager);
            transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
            transaction.setTimeout(15);
            try {
                Long id = transaction.execute(status -> {
                    // 두 작업 모두 DB 연결과 트랜잭션을 확보한 뒤 INSERT를 시작한다.
                    repository.count();
                    ready.countDown();
                    awaitBothTransactions(ready);
                    return repository.saveAndFlush(factory.get()).getId();
                });
                // execute가 반환된 시점에는 flush뿐 아니라 커밋까지 완료되어 있다.
                return new SaveResult(id, null);
            } catch (RuntimeException failure) {
                return new SaveResult(null, failure);
            }
        };
    }

    private void awaitBothTransactions(CountDownLatch ready) {
        try {
            if (!ready.await(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("두 트랜잭션이 제한 시간 안에 준비되지 않았습니다.");
            }
        } catch (InterruptedException failure) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("동시 저장 대기가 중단되었습니다.", failure);
        }
    }

    private void assertOneCommitAndOneUniqueViolation(List<SaveResult> results, String constraintName) {
        assertThat(results.stream().filter(result -> result.failure() == null).toList())
                .singleElement().extracting(SaveResult::id).isNotNull();
        var failures = results.stream().map(SaveResult::failure).filter(java.util.Objects::nonNull).toList();
        assertThat(failures).hasSize(1);
        assertThat(failures.getFirst()).isInstanceOf(DataIntegrityViolationException.class);

        Throwable cause = failures.getFirst();
        while (!(cause instanceof ConstraintViolationException) && cause.getCause() != null) {
            cause = cause.getCause();
        }
        assertThat(cause).isInstanceOf(ConstraintViolationException.class);
        var violation = (ConstraintViolationException) cause;
        assertThat(violation.getSQLState()).isEqualTo("23505");
        assertThat(violation.getConstraintName()).isEqualTo(constraintName);
    }

    private record SaveResult(Long id, RuntimeException failure) {}
}
