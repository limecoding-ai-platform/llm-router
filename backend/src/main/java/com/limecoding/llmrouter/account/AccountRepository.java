package com.limecoding.llmrouter.account;

import org.springframework.data.jpa.repository.JpaRepository;

public interface AccountRepository extends JpaRepository<Account, Long> {
    boolean existsByRole(AccountRole role);
    java.util.Optional<Account> findByRole(AccountRole role);
    java.util.Optional<Account> findByEmail(String email);
    boolean existsByEmail(String email);
}
