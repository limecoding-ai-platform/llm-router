package com.limecoding.llmrouter.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import com.limecoding.llmrouter.support.PostgresTestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

/**
 * Testcontainers가 준비한 테스트 전용 PostgreSQL을 사용한다.
 * Flyway로 실제 스키마를 적용하고 각 테스트의 계정 데이터는 롤백한다.
 */
@SpringBootTest
@ActiveProfiles("test")
@Import(PostgresTestConfiguration.class)
@Transactional
class AccountRepositoryTest {
    @Autowired
    private AccountRepository repository;
    @Autowired
    private EntityManager entityManager;

    @DisplayName("계정을 처음 저장하면 DB에서 식별자를 부여한다")
    @Test
    void first_account_save_assigns_database_generated_id() {
        // Given
        Account account = Account.createUser("user@example.com", "test-only-password-hash", "저장 테스트 사용자");

        // When
        Account saved = repository.saveAndFlush(account);

        // Then
        assertThat(saved.getId()).isNotNull();
    }

    @DisplayName("계정을 처음 저장하면 DB에서 생성 시각을 부여하고 계정에 반영한다")
    @Test
    void first_account_save_returns_database_generated_creation_time() {
        // Given
        Account account = Account.createUser("user@example.com", "test-only-password-hash", "저장 테스트 사용자");

        // When
        Account saved = repository.saveAndFlush(account);

        // Then
        assertThat(saved.getCreatedAt()).isNotNull();
    }

    @DisplayName("수정하거나 로그인하지 않은 계정을 처음 저장하면 두 시각은 없는 상태로 유지된다")
    @Test
    void first_account_save_leaves_update_and_login_times_absent() {
        // Given
        Account account = Account.createUser("user@example.com", "test-only-password-hash", "저장 테스트 사용자");

        // When
        Account saved = repository.saveAndFlush(account);

        // Then
        assertSoftly(softly -> {
            softly.assertThat(saved.getUpdatedAt()).isNull();
            softly.assertThat(saved.getLastLoginAt()).isNull();
        });
    }

    @DisplayName("저장한 계정을 다시 조회하면 이메일·비밀번호 해시·표시 이름·역할·상태가 유지된다")
    @ParameterizedTest(name = "{displayName} [역할: {0}]")
    @EnumSource(AccountRole.class)
    void saved_account_reload_preserves_identity_credentials_role_and_status(AccountRole role) {
        // Given
        Account saved = repository.saveAndFlush(createAccount(role));
        Long id = saved.getId();
        // 같은 객체를 반환받지 않도록 비우고 실제 DB에서 읽는다.
        entityManager.clear();

        // When
        Account reloaded = repository.findById(id).orElseThrow();

        // Then
        assertSoftly(softly -> {
            softly.assertThat(reloaded).isNotSameAs(saved);
            softly.assertThat(reloaded.getId()).isEqualTo(id);
            softly.assertThat(reloaded.getEmail()).isEqualTo(saved.getEmail());
            softly.assertThat(reloaded.getPasswordHash()).isEqualTo(saved.getPasswordHash());
            softly.assertThat(reloaded.getDisplayName()).isEqualTo(saved.getDisplayName());
            softly.assertThat(reloaded.getRole()).isEqualTo(saved.getRole());
            softly.assertThat(reloaded.getStatus()).isEqualTo(saved.getStatus());
        });
    }

    @DisplayName("저장 후 수정하거나 로그인하지 않은 계정을 다시 조회하면 생성 시각은 유지되고 수정·로그인 시각은 없다")
    @Test
    void saved_account_reload_preserves_creation_time_without_update_or_login_history() {
        // Given
        Account account = Account.createUser("user@example.com", "test-only-password-hash", "저장 테스트 사용자");
        Account saved = repository.saveAndFlush(account);
        Long id = saved.getId();
        entityManager.clear();

        // When
        Account reloaded = repository.findById(id).orElseThrow();

        // Then
        assertSoftly(softly -> {
            softly.assertThat(reloaded.getCreatedAt()).isNotNull();
            softly.assertThat(reloaded.getCreatedAt()).isEqualTo(saved.getCreatedAt());
            softly.assertThat(reloaded.getUpdatedAt()).isNull();
            softly.assertThat(reloaded.getLastLoginAt()).isNull();
        });
    }

    private static Account createAccount(AccountRole role) {
        String email = role.name().toLowerCase(java.util.Locale.ROOT) + "@example.com";
        String passwordHash = "test-only-password-hash";
        String displayName = "저장 테스트 사용자";
        return switch (role) {
            case MASTER -> Account.createMaster(passwordHash);
            case ADMIN -> Account.createAdmin(email, passwordHash, displayName);
            case USER -> Account.createUser(email, passwordHash, displayName);
        };
    }
}
