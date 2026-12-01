package com.limecoding.llmrouter.api;

import com.limecoding.llmrouter.account.AccountView;
import com.limecoding.llmrouter.account.ConsoleAccountService;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.JsonNode;

@RestController
@RequestMapping("/api/admins")
public class AdminController {
    private final ConsoleAccountService accounts;
    public AdminController(ConsoleAccountService accounts) { this.accounts = accounts; }
    @PostMapping
    public ResponseEntity<AccountView> create(@RequestBody JsonNode body) {
        RequestFields.allow(body, "email", "displayName", "password");
        var admin = accounts.createAdmin(RequestFields.text(body, "email"),
                RequestFields.text(body, "displayName"), RequestFields.text(body, "password"));
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore()).body(admin);
    }
}
