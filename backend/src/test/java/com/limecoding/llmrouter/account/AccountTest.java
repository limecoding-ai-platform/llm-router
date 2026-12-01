package com.limecoding.llmrouter.account;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

class AccountTest {
    private static final String PASSWORD_HASH = "test-only-password-hash";
    private static final String EMAIL = "operator@example.com";
    private static final String DISPLAY_NAME = "사용자";

    // 공통 생성자의 검증은 대표 계정(USER)으로 확인한다.
    // 이메일은 두 팩터리에서 각각 검증하므로 ADMIN과 USER 경로를 별도로 확인한다.

    @DisplayName("계정을 생성할 때 비밀번호 해시가 없거나 공백뿐이면 생성을 거부한다")
    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "   ", "\t", "\n"})
    void account_creation_with_missing_or_blank_password_hash_is_rejected(String passwordHash) {
        // Given
        String email = EMAIL;
        String displayName = DISPLAY_NAME;

        // When & Then
        assertThatThrownBy(() -> Account.createUser(email, passwordHash, displayName))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @DisplayName("계정을 생성할 때 표시 이름이 없거나 공백뿐이면 생성을 거부한다")
    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "   ", "\t", "\n"})
    void account_creation_with_missing_or_blank_display_name_is_rejected(String displayName) {
        // Given
        String email = EMAIL;
        String passwordHash = PASSWORD_HASH;

        // When & Then
        assertThatThrownBy(() -> Account.createUser(email, passwordHash, displayName))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @DisplayName("관리자 계정을 생성할 때 이메일이 없거나 공백뿐이면 생성을 거부한다")
    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "   ", "\t", "\n"})
    void admin_account_creation_with_missing_or_blank_email_is_rejected(String email) {
        // Given
        String passwordHash = PASSWORD_HASH;
        String displayName = DISPLAY_NAME;

        // When & Then
        assertThatThrownBy(() -> Account.createAdmin(email, passwordHash, displayName))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @DisplayName("일반 사용자 계정을 생성할 때 이메일이 없거나 공백뿐이면 생성을 거부한다")
    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "   ", "\t", "\n"})
    void user_account_creation_with_missing_or_blank_email_is_rejected(String email) {
        // Given
        String passwordHash = PASSWORD_HASH;
        String displayName = DISPLAY_NAME;

        // When & Then
        assertThatThrownBy(() -> Account.createUser(email, passwordHash, displayName))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("마스터 계정을 생성하면 MASTER 역할이 부여된다")
    void master_account_creation_assigns_master_role() {
        // Given
        String passwordHash = PASSWORD_HASH;

        // When
        Account account = Account.createMaster(passwordHash);

        // Then
        assertThat(account.getRole()).isEqualTo(AccountRole.MASTER);
    }

    @Test
    @DisplayName("관리자 계정을 생성하면 ADMIN 역할이 부여된다")
    void admin_account_creation_assigns_admin_role() {
        // Given
        String passwordHash = PASSWORD_HASH;
        String email = EMAIL;
        String displayName = DISPLAY_NAME;

        // When
        Account account = Account.createAdmin(email, passwordHash, displayName);

        // Then
        assertThat(account.getRole()).isEqualTo(AccountRole.ADMIN);
    }

    @Test
    @DisplayName("일반 사용자 계정을 생성하면 USER 역할이 부여된다")
    void user_account_creation_assigns_user_role() {
        // Given
        String passwordHash = PASSWORD_HASH;
        String email = EMAIL;
        String displayName = DISPLAY_NAME;

        // When
        Account account = Account.createUser(email, passwordHash, displayName);

        // Then
        assertThat(account.getRole()).isEqualTo(AccountRole.USER);
    }

    @Test
    @DisplayName("마스터 계정을 생성하면 이메일은 없는 상태로 유지된다")
    void master_account_creation_leaves_email_absent() {
        // Given
        String passwordHash = PASSWORD_HASH;

        // When
        Account account = Account.createMaster(passwordHash);

        // Then
        assertThat(account.getEmail()).isNull();
    }

    @Test
    @DisplayName("마스터 계정을 생성하면 표시 이름이 Root로 설정된다")
    void master_account_creation_sets_display_name_to_root() {
        // Given
        String passwordHash = PASSWORD_HASH;

        // When
        Account account = Account.createMaster(passwordHash);

        // Then
        assertThat(account.getDisplayName()).isEqualTo("Root");
    }

    @Test
    @DisplayName("관리자 계정을 생성하면 입력한 이메일과 표시 이름을 사용한다")
    void admin_account_creation_preserves_email_and_display_name() {
        // Given
        String passwordHash = PASSWORD_HASH;
        String email = EMAIL;
        String displayName = DISPLAY_NAME;

        // When
        Account account = Account.createAdmin(email, passwordHash, displayName);

        // Then
        assertSoftly(softly -> {
            softly.assertThat(account.getEmail()).isEqualTo(email);
            softly.assertThat(account.getDisplayName()).isEqualTo(displayName);
        });
    }

    @Test
    @DisplayName("일반 사용자 계정을 생성하면 입력한 이메일과 표시 이름을 사용한다")
    void user_account_creation_preserves_email_and_display_name() {
        // Given
        String passwordHash = PASSWORD_HASH;
        String email = EMAIL;
        String displayName = DISPLAY_NAME;

        // When
        Account account = Account.createUser(email, passwordHash, displayName);

        // Then
        assertSoftly(softly -> {
            softly.assertThat(account.getEmail()).isEqualTo(email);
            softly.assertThat(account.getDisplayName()).isEqualTo(displayName);
        });
    }

    @Test
    @DisplayName("계정을 생성하면 활성 상태로 시작한다")
    void account_creation_starts_with_active_status() {
        // Given
        String passwordHash = PASSWORD_HASH;
        String email = EMAIL;
        String displayName = DISPLAY_NAME;

        // When
        Account account = Account.createUser(email, passwordHash, displayName);

        // Then
        assertThat(account.getStatus()).isEqualTo(AccountStatus.ACTIVE);
    }

    @Test
    @DisplayName("계정을 생성하면 전달받은 비밀번호 해시를 그대로 보관한다")
    void account_creation_preserves_supplied_password_hash() {
        // Given
        String passwordHash = PASSWORD_HASH;
        String email = EMAIL;
        String displayName = DISPLAY_NAME;

        // When
        Account account = Account.createUser(email, passwordHash, displayName);

        // Then
        assertThat(account.getPasswordHash()).isEqualTo(passwordHash);
    }

    @Test
    @DisplayName("계정을 생성하고 아직 저장하지 않으면 식별자와 생성 시각은 없다")
    void account_creation_before_saving_has_no_id_or_creation_time() {
        // Given
        String passwordHash = PASSWORD_HASH;
        String email = EMAIL;
        String displayName = DISPLAY_NAME;

        // When
        Account account = Account.createUser(email, passwordHash, displayName);

        // Then
        assertSoftly(softly -> {
            softly.assertThat(account.getId()).isNull();
            softly.assertThat(account.getCreatedAt()).isNull();
        });
    }

    @Test
    @DisplayName("계정을 생성하면 수정 시각과 마지막 로그인 시각은 없다")
    void account_creation_has_no_update_or_login_history() {
        // Given
        String passwordHash = PASSWORD_HASH;
        String email = EMAIL;
        String displayName = DISPLAY_NAME;

        // When
        Account account = Account.createUser(email, passwordHash, displayName);

        // Then
        assertSoftly(softly -> {
            softly.assertThat(account.getUpdatedAt()).isNull();
            softly.assertThat(account.getLastLoginAt()).isNull();
        });
    }

}
