package com.limecoding.llmrouter.account;

public record AccountView(Long id, String email, String displayName, AccountRole role) {
    public static AccountView from(Account account) {
        return new AccountView(account.getId(), account.getEmail(), account.getDisplayName(), account.getRole());
    }
}
