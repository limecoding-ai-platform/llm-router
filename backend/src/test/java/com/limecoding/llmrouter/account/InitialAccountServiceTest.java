package com.limecoding.llmrouter.account;

import com.limecoding.llmrouter.support.PostgresTestConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

/** 서비스의 실제 커밋과 롤백을 확인하기 위해 테스트 전체를 트랜잭션으로 감싸지 않는다. */
@SpringBootTest
@ActiveProfiles("test")
@Import(PostgresTestConfiguration.class)
class InitialAccountServiceTest {
    @Autowired
    private InitialAccountService service;
    @Autowired
    private AccountRepository repository;

    @BeforeEach
    @AfterEach
    void clearAccounts() {
        repository.deleteAllInBatch();
    }

    @Test
    @DisplayName("마스터가 없는 상태에서 초기 설정 여부를 조회하면 미완료로 판단한다")
    void initialization_check_without_master_returns_false() {
        // Given: 일반 계정의 존재는 초기 설정 완료를 의미하지 않는다.
        repository.saveAndFlush(Account.createUser("user@example.com", "user-hash", "사용자"));

        // When
        boolean initialized = service.isInitialized();

        // Then
        assertThat(initialized).isFalse();
    }

    @Test
    @DisplayName("마스터가 존재하는 상태에서 초기 설정 여부를 조회하면 완료로 판단한다")
    void initialization_check_with_master_returns_true() {
        // Given
        repository.saveAndFlush(Account.createMaster("master-hash"));

        // When
        boolean initialized = service.isInitialized();

        // Then
        assertThat(initialized).isTrue();
    }

    @Test
    @DisplayName("빈 DB에서 최초 계정을 구성하면 마스터와 관리자가 입력한 정보로 함께 저장된다")
    void initial_account_creation_in_empty_database_saves_master_and_admin() {
        // Given
        var command = new InitialAccountCommand("master-hash", "admin@example.com", "admin-hash", "첫 관리자");

        // When
        service.initialize(command);

        // Then: 서비스 반환 후 새 조회로 커밋된 두 계정을 확인한다.
        assertAccountsMatch(command);
        assertThat(service.isInitialized()).isTrue();
    }

    @Test
    @DisplayName("초기 계정 구성을 완료한 뒤 다시 요청하면 거부하고 기존 계정 정보를 유지한다")
    void initialization_after_completion_is_rejected_without_changing_accounts() {
        // Given
        var original = new InitialAccountCommand("original-master-hash", "original@example.com",
                "original-admin-hash", "기존 관리자");
        service.initialize(original);
        List<Long> originalIds = repository.findAll().stream().map(Account::getId).toList();
        var repeated = new InitialAccountCommand("replacement-master-hash", "replacement@example.com",
                "replacement-admin-hash", "새 관리자");

        // When & Then
        assertThatThrownBy(() -> service.initialize(repeated)).isInstanceOf(AlreadyInitializedException.class);
        assertAccountsMatch(original);
        assertThat(repository.findAll()).extracting(Account::getId)
                .containsExactlyInAnyOrderElementsOf(originalIds);
    }

    @Test
    @DisplayName("최초 관리자의 이메일이 기존 사용자와 중복되면 구성을 거부하고 마스터도 남기지 않는다")
    void initial_account_creation_with_duplicate_admin_email_rolls_back_new_accounts() {
        // Given
        String email = "existing@example.com";
        Account existing = repository.saveAndFlush(Account.createUser(email, "existing-hash", "기존 사용자"));
        var command = new InitialAccountCommand("master-hash", email, "admin-hash", "첫 관리자");

        // When & Then
        assertThatThrownBy(() -> service.initialize(command)).isInstanceOf(DataIntegrityViolationException.class);
        assertThat(repository.findAll()).singleElement().satisfies(account -> {
            assertThat(account.getId()).isEqualTo(existing.getId());
            assertThat(account.getRole()).isEqualTo(AccountRole.USER);
            assertThat(account.getEmail()).isEqualTo(email);
            assertThat(account.getPasswordHash()).isEqualTo("existing-hash");
            assertThat(account.getDisplayName()).isEqualTo("기존 사용자");
        });
        assertThat(service.isInitialized()).isFalse();
    }

    @Test
    @DisplayName("서로 다른 관리자 정보로 초기 구성을 동시에 요청하면 한 요청만 성공하고 그 요청의 두 계정만 저장된다")
    void concurrent_initialization_commits_only_the_winning_master_and_admin() throws Exception {
        // Given
        var first = new InitialAccountCommand("first-master-hash", "first@example.com", "first-admin-hash", "첫 요청");
        var second = new InitialAccountCommand("second-master-hash", "second@example.com", "second-admin-hash", "두 번째 요청");

        // When
        List<InitializationResult> results = initializeConcurrently(first, second);

        // Then
        var successes = results.stream().filter(result -> result.failure() == null).toList();
        assertThat(successes).hasSize(1);
        assertThat(results.stream().filter(result -> result.failure() != null).toList())
                .singleElement().satisfies(result ->
                        assertThat(result.failure()).isInstanceOf(AlreadyInitializedException.class));
        assertAccountsMatch(successes.getFirst().command());
    }

    private void assertAccountsMatch(InitialAccountCommand command) {
        List<Account> accounts = repository.findAll();
        assertThat(accounts).hasSize(2);
        assertThat(accounts).filteredOn(account -> account.getRole() == AccountRole.MASTER)
                .singleElement().satisfies(master -> assertSoftly(softly -> {
                    softly.assertThat(master.getEmail()).isNull();
                    softly.assertThat(master.getPasswordHash()).isEqualTo(command.masterPasswordHash());
                    softly.assertThat(master.getDisplayName()).isEqualTo("Root");
                    softly.assertThat(master.getStatus()).isEqualTo(AccountStatus.ACTIVE);
                }));
        assertThat(accounts).filteredOn(account -> account.getRole() == AccountRole.ADMIN)
                .singleElement().satisfies(admin -> assertSoftly(softly -> {
                    softly.assertThat(admin.getEmail()).isEqualTo(command.adminEmail());
                    softly.assertThat(admin.getPasswordHash()).isEqualTo(command.adminPasswordHash());
                    softly.assertThat(admin.getDisplayName()).isEqualTo(command.adminDisplayName());
                    softly.assertThat(admin.getStatus()).isEqualTo(AccountStatus.ACTIVE);
                }));
    }

    private List<InitializationResult> initializeConcurrently(InitialAccountCommand first, InitialAccountCommand second)
            throws Exception {
        var ready = new CountDownLatch(2);
        var executor = Executors.newFixedThreadPool(2);
        try {
            var firstResult = executor.submit(initializationTask(first, ready));
            var secondResult = executor.submit(initializationTask(second, ready));
            return List.of(firstResult.get(20, TimeUnit.SECONDS), secondResult.get(20, TimeUnit.SECONDS));
        } finally {
            executor.shutdownNow();
            if (!executor.awaitTermination(15, TimeUnit.SECONDS)) {
                throw new IllegalStateException("초기 구성 요청이 제한 시간 안에 종료되지 않았습니다.");
            }
        }
    }

    private Callable<InitializationResult> initializationTask(InitialAccountCommand command, CountDownLatch ready) {
        return () -> {
            ready.countDown();
            if (!ready.await(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("두 초기 구성 요청이 준비되지 않았습니다.");
            }
            // 각 스레드의 서비스 호출이 자체 트랜잭션 경계를 소유해야 한다.
            try {
                service.initialize(command);
                return new InitializationResult(command, null);
            } catch (RuntimeException failure) {
                return new InitializationResult(command, failure);
            }
        };
    }

    private record InitializationResult(InitialAccountCommand command, RuntimeException failure) {}
}
