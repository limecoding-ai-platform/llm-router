package com.limecoding.llmrouter.api;

import com.limecoding.llmrouter.support.PostgresTestConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "console.allowed-origins=http://localhost:5173")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(PostgresTestConfiguration.class)
class ConsoleAuthIntegrationTest {
    @Test
    void only_configured_origins_can_send_credentialed_requests() throws Exception {
        mvc.perform(options("/api/auth/login").header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "POST")
                        .header("Access-Control-Request-Headers", "content-type,x-csrf-token"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"))
                .andExpect(header().string("Access-Control-Allow-Credentials", "true"));
        mvc.perform(options("/api/auth/login").header("Origin", "https://untrusted.example")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
    }
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper mapper;
    @Autowired org.springframework.security.crypto.password.PasswordEncoder encoder;
    @Autowired org.springframework.web.client.RestClient.Builder clientBuilder;
    @Autowired io.micrometer.tracing.Tracer tracer;
    @Autowired io.micrometer.tracing.propagation.Propagator propagator;
    MockHttpSession session;
    String csrf;
    String address;

    @BeforeEach
    void resetAccounts() {
        jdbc.update("DELETE FROM accounts");
        session = null;
        address = java.util.UUID.randomUUID().toString();
    }

    @Test
    void master_can_setup_login_create_admin_and_both_can_logout() throws Exception {
        mvc.perform(post("/api/setup").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"Master123!\"}"))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
        refreshCsrf();
        String previousSession = session.getId();
        login("/api/auth/master/login", "{\"password\":\"Master123!\"}", 200);
        assertThat(session.getId()).isNotEqualTo(previousSession);
        mvc.perform(get("/api/auth/me").session(session))
                .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("MASTER"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
        refreshCsrf();
        String admin = "{\"email\":\" Admin@Example.com \",\"displayName\":\"운영자\",\"password\":\"Admin123!\"}";
        mvc.perform(post("/api/admins").session(session).header("X-CSRF-TOKEN", csrf)
                        .contentType(MediaType.APPLICATION_JSON).content(admin))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.role").value("ADMIN"))
                .andExpect(jsonPath("$.email").value("admin@example.com"))
                .andExpect(jsonPath("$.password").doesNotExist());
        mvc.perform(post("/api/admins").session(session).header("X-CSRF-TOKEN", csrf)
                        .contentType(MediaType.APPLICATION_JSON).content(admin))
                .andExpect(status().isConflict());
        String hash = jdbc.queryForObject("SELECT password_hash FROM accounts WHERE role='ADMIN'", String.class);
        assertThat(hash).startsWith("$argon2id$").doesNotContain("Admin123!");
        mvc.perform(post("/api/auth/logout").session(session).header("X-CSRF-TOKEN", csrf))
                .andExpect(status().isNoContent());
        assertThat(session.isInvalid()).isTrue();
        mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
        session = null;
        refreshCsrf();
        login("/api/auth/login", "{\"email\":\"admin@example.com\",\"password\":\"Admin123!\"}", 200);
        mvc.perform(get("/api/auth/me").session(session))
                .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("ADMIN"));
        refreshCsrf();
        mvc.perform(post("/api/admins").session(session).header("X-CSRF-TOKEN", csrf)
                        .contentType(MediaType.APPLICATION_JSON).content(admin))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/auth/logout").session(session).header("X-CSRF-TOKEN", csrf))
                .andExpect(status().isNoContent());
        assertThat(session.isInvalid()).isTrue();
    }

    @Test
    void rejects_missing_csrf_bad_credentials_and_forged_role() throws Exception {
        mvc.perform(post("/api/setup").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"Master123!\"}"))
                .andExpect(status().isNoContent());
        mvc.perform(post("/api/auth/master/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"Master123!\"}"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.traceId").isString());
        refreshCsrf();
        login("/api/auth/master/login", "{\"password\":\"Wrong123!\"}", 401);
        login("/api/auth/login", "{\"email\":\"master\",\"password\":\"Master123!\",\"role\":\"MASTER\"}", 400);
        login("/api/auth/login", "{\"email\":\"master\",\"password\":\"Master123!\"}", 401);
        mvc.perform(post("/api/admins").session(session).header("X-CSRF-TOKEN", csrf)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/setup").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"Master123!\"}"))
                .andExpect(status().isConflict());
    }

    private void refreshCsrf() throws Exception {
        var request = get("/api/auth/csrf");
        if (session != null) request.session(session);
        var result = mvc.perform(request).andExpect(status().isOk()).andReturn();
        session = (MockHttpSession) result.getRequest().getSession(false);
        csrf = mapper.readTree(result.getResponse().getContentAsString()).get("token").asString();
    }

    private MvcResult login(String path, String body, int expected) throws Exception {
        var result = mvc.perform(post(path).session(session).header("X-CSRF-TOKEN", csrf)
                        .with(request -> { request.setRemoteAddr(address); return request; })
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().is(expected)).andReturn();
        session = (MockHttpSession) result.getRequest().getSession(false);
        return result;
    }

    @Test
    void disabled_admin_and_user_cannot_use_admin_login() throws Exception {
        var hash = encoder.encode("Admin123!");
        jdbc.update("INSERT INTO accounts(email,password_hash,role,display_name,status) VALUES (?,?, 'ADMIN','disabled','DISABLED')",
                "disabled@example.com", hash);
        jdbc.update("INSERT INTO accounts(email,password_hash,role,display_name,status) VALUES (?,?, 'USER','user','ACTIVE')",
                "user@example.com", hash);
        refreshCsrf();
        login("/api/auth/login", "{\"email\":\"disabled@example.com\",\"password\":\"Admin123!\"}", 401);
        login("/api/auth/login", "{\"email\":\"user@example.com\",\"password\":\"Admin123!\"}", 401);
        mvc.perform(get("/api/auth/me").session(session)).andExpect(status().isUnauthorized());
    }

    @Test
    void master_cannot_create_another_master_or_bypass_password_policy() throws Exception {
        mvc.perform(post("/api/setup").contentType(MediaType.APPLICATION_JSON).content("{\"password\":\"Master123!\"}"))
                .andExpect(status().isNoContent());
        refreshCsrf();
        login("/api/auth/master/login", "{\"password\":\"Master123!\"}", 200);
        refreshCsrf();
        mvc.perform(post("/api/admins").session(session).header("X-CSRF-TOKEN", csrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"MASTER\",\"email\":\"x@example.com\",\"password\":\"Admin123!\",\"displayName\":\"X\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/admins").session(session).header("X-CSRF-TOKEN", csrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"x@example.com\",\"password\":\"bad\",\"displayName\":\"X\"}"))
                .andExpect(status().is(422)).andExpect(jsonPath("$.violations").isArray());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM accounts", Integer.class)).isEqualTo(1);
    }

    @Test
    void login_attempts_are_limited() throws Exception {
        refreshCsrf();
        for (int i = 0; i < 10; i++) login("/api/auth/master/login", "{\"password\":\"Wrong123!\"}", 401);
        login("/api/auth/master/login", "{\"password\":\"Wrong123!\"}", 429);
    }

    @Test
    void null_characters_are_rejected_before_database_access() throws Exception {
        refreshCsrf();
        login("/api/auth/login", "{\"email\":\"bad\\u0000@example.com\",\"password\":\"Admin123!\"}", 401);
        mvc.perform(post("/api/setup").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"Master123!\"}"))
                .andExpect(status().isNoContent());
        login("/api/auth/master/login", "{\"password\":\"Master123!\"}", 200);
        refreshCsrf();
        for (String input : java.util.List.of(
                "{\"email\":\"bad\\u0000@example.com\",\"displayName\":\"Name\",\"password\":\"Admin123!\"}",
                "{\"email\":\"admin@example.com\",\"displayName\":\"Bad\\u0000Name\",\"password\":\"Admin123!\"}")) {
            mvc.perform(post("/api/admins").session(session).header("X-CSRF-TOKEN", csrf)
                            .contentType(MediaType.APPLICATION_JSON).content(input))
                    .andExpect(status().is(422));
        }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM accounts", Integer.class)).isEqualTo(1);
    }

    @Test
    void api_key_rejection_keeps_openai_body_and_adds_traceparent() throws Exception {
        mvc.perform(get("/v1/models").header("traceparent", "00-0123456789abcdef0123456789abcdef-0123456789abcdef-00"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("invalid_api_key"))
                .andExpect(jsonPath("$.traceId").doesNotExist())
                .andExpect(header().string("traceparent", org.hamcrest.Matchers.startsWith("00-0123456789abcdef0123456789abcdef-")));
    }

    @Test
    void outbound_calls_share_trace_without_vendor_state_or_baggage() {
        var builder = clientBuilder.clone();
        var server = org.springframework.test.web.client.MockRestServiceServer.bindTo(builder).build();
        server.expect(org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo("https://provider.test/ping"))
                .andExpect(request -> {
                    assertThat(request.getHeaders().getFirst("traceparent"))
                            .startsWith("00-0123456789abcdef0123456789abcdef-");
                    assertThat(request.getHeaders().containsHeader("tracestate")).isFalse();
                    assertThat(request.getHeaders().containsHeader("baggage")).isFalse();
                })
                .andRespond(org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess("{}", MediaType.APPLICATION_JSON));
        var incoming = java.util.Map.of("traceparent", "00-0123456789abcdef0123456789abcdef-0123456789abcdef-01",
                "tracestate", "vendor=private", "baggage", "secret=private");
        var span = propagator.extract(incoming, (carrier, key) -> carrier.get(key)).name("test-parent").start();
        try (var scope = tracer.withSpan(span)) {
            builder.build().get().uri("https://provider.test/ping").retrieve().toBodilessEntity();
        } finally { span.end(); }
        server.verify();
    }
}
