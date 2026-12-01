package com.limecoding.llmrouter.account;

import jakarta.persistence.*;
import lombok.Getter;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

import java.time.Instant;

@Getter
@Table(name = "accounts")
@Entity
public class Account {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "email")
    private String email;

    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false, length = 10)
    private AccountRole role;

    @Column(name = "display_name", nullable = false)
    private String displayName;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 10)
    private AccountStatus status;

    @Column(name = "last_login_at")
    private Instant lastLoginAt;

    @Generated(
            event = EventType.INSERT
    )
    @Column(
            name = "created_at",
            nullable = false,
            insertable = false,
            updatable = false
    )
    private Instant createdAt;

    @Column(name = "updated_at")
    private Instant updatedAt;

    protected Account() {
    }

    public void recordLogin() {
        this.lastLoginAt = Instant.now();
    }

    private Account(
            String email,
            String passwordHash,
            String displayName,
            AccountRole role
    ) {
        if (passwordHash == null || passwordHash.isBlank()) {
            throw new IllegalArgumentException("비밀번호 해시는 필수입니다.");
        }
        if (displayName == null || displayName.isBlank()) {
            throw new IllegalArgumentException("표시 이름은 필수입니다.");
        }

        this.email = email;
        this.passwordHash = passwordHash;
        this.displayName = displayName;
        this.role = role;
        this.status = AccountStatus.ACTIVE;
    }

    public static Account createMaster(String passwordHash) {
        return new Account(
                null, passwordHash, "Root", AccountRole.MASTER
        );
    }

    public static Account createAdmin(String email, String passwordHash, String displayName) {
        if (email == null || email.isBlank()) {
            throw new IllegalArgumentException("이메일은 필수입니다.");
        }

        return new Account(
                email, passwordHash, displayName, AccountRole.ADMIN
        );
    }

    public static Account createUser(String email, String passwordHash, String displayName) {
        if (email == null || email.isBlank()) {
            throw new IllegalArgumentException("이메일은 필수입니다.");
        }

        return new Account(
                email, passwordHash, displayName, AccountRole.USER
        );
    }
}
