package com.limecoding.llmrouter.api;

import com.limecoding.llmrouter.account.AccountView;
import com.limecoding.llmrouter.account.ConsoleAccountService;
import com.limecoding.llmrouter.api.auth.LoginAttemptLimiter;
import jakarta.servlet.http.*;
import org.springframework.http.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.JsonNode;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class ConsoleAuthController {
    private final ConsoleAccountService accounts;
    private final SecurityContextRepository contexts;
    private final SessionAuthenticationStrategy sessions;
    private final LoginAttemptLimiter limiter;
    public ConsoleAuthController(ConsoleAccountService accounts, SecurityContextRepository contexts,
                                 SessionAuthenticationStrategy sessions, LoginAttemptLimiter limiter) {
        this.accounts = accounts; this.contexts = contexts; this.sessions = sessions; this.limiter = limiter;
    }
    @GetMapping("/csrf")
    public ResponseEntity<Map<String, String>> csrf(CsrfToken token) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(Map.of("headerName", token.getHeaderName(), "token", token.getToken()));
    }
    @PostMapping("/master/login")
    public ResponseEntity<AccountView> masterLogin(@RequestBody JsonNode body, HttpServletRequest request, HttpServletResponse response) {
        RequestFields.allow(body, "password");
        return login(true, null, RequestFields.text(body, "password"), request, response);
    }
    @PostMapping("/login")
    public ResponseEntity<AccountView> login(@RequestBody JsonNode body, HttpServletRequest request, HttpServletResponse response) {
        RequestFields.allow(body, "email", "password");
        return login(false, RequestFields.text(body, "email"), RequestFields.text(body, "password"), request, response);
    }
    private ResponseEntity<AccountView> login(boolean master, String email, String password,
                                              HttpServletRequest request, HttpServletResponse response) {
        limiter.check(request.getRemoteAddr());
        AccountView account = accounts.login(master, email, password);
        var authentication = UsernamePasswordAuthenticationToken.authenticated(account.id().toString(), null,
                List.of(new SimpleGrantedAuthority("ROLE_" + account.role())));
        sessions.onAuthentication(authentication, request, response);
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        contexts.saveContext(context, request, response);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(account);
    }
    @GetMapping("/me")
    public ResponseEntity<AccountView> me(Authentication authentication) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(accounts.current(Long.parseLong(authentication.getName())));
    }
}
