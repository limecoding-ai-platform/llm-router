package com.limecoding.llmrouter.config;

import com.limecoding.llmrouter.api.ProblemResponses;
import io.micrometer.tracing.Tracer;
import org.springframework.context.annotation.*;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.session.*;
import org.springframework.security.web.context.*;
import org.springframework.security.web.csrf.*;
import tools.jackson.databind.ObjectMapper;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration(proxyBeanMethods = false)
@EnableMethodSecurity
public class ConsoleSecurityConfig {
    @Bean
    SecurityContextRepository consoleSecurityContexts() { return new HttpSessionSecurityContextRepository(); }
    @Bean
    CsrfTokenRepository consoleCsrfTokens() { return new HttpSessionCsrfTokenRepository(); }
    @Bean
    SessionAuthenticationStrategy consoleSessionStrategy(CsrfTokenRepository tokens) {
        return new CompositeSessionAuthenticationStrategy(List.of(
                new ChangeSessionIdAuthenticationStrategy(), new CsrfAuthenticationStrategy(tokens)));
    }
    @Bean
    SecurityFilterChain consoleSecurity(HttpSecurity http, SecurityContextRepository contexts,
                                        CsrfTokenRepository tokens, Tracer tracer, ObjectMapper mapper,
                                        @Value("${console.allowed-origins:}") List<String> origins) throws Exception {
        var problems = new ProblemResponses(tracer);
        var cors = new CorsConfiguration();
        cors.setAllowedOrigins(origins.stream().map(String::strip).filter(s -> !s.isEmpty()).toList());
        cors.setAllowedMethods(List.of("GET", "POST", "OPTIONS"));
        cors.setAllowedHeaders(List.of("Content-Type", "X-CSRF-TOKEN", "traceparent"));
        cors.setExposedHeaders(List.of("traceparent"));
        cors.setAllowCredentials(true);
        var corsSource = new UrlBasedCorsConfigurationSource();
        corsSource.registerCorsConfiguration("/api/**", cors);
        http.securityMatcher("/api/**")
                .cors(config -> config.configurationSource(corsSource))
                .securityContext(context -> context.securityContextRepository(contexts))
                .requestCache(cache -> cache.disable())
                .csrf(csrf -> csrf.csrfTokenRepository(tokens).ignoringRequestMatchers("/api/setup"))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.GET, "/api/setup", "/api/auth/csrf").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/setup", "/api/auth/login", "/api/auth/master/login").permitAll()
                        .requestMatchers("/api/admins", "/api/admins/**").hasRole("MASTER")
                        .requestMatchers("/api/**").hasAnyRole("MASTER", "ADMIN")
                        .anyRequest().denyAll())
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint((request, response, exception) ->
                                problems.write(response, mapper, 401, "authentication-required", "로그인이 필요합니다."))
                        .accessDeniedHandler((request, response, exception) ->
                                problems.write(response, mapper, 403,
                                        exception instanceof CsrfException ? "csrf-invalid" : "access-denied",
                                        exception instanceof CsrfException ? "요청 인증 토큰을 갱신해주세요." : "접근 권한이 없습니다.")))
                .logout(logout -> logout.logoutUrl("/api/auth/logout")
                        .deleteCookies("JSESSIONID")
                        .logoutSuccessHandler((request, response, authentication) -> {
                            response.setStatus(204);
                            response.setHeader("Cache-Control", "no-store");
                        }));
        return http.build();
    }
}
