package com.limecoding.llmrouter.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

@Configuration
public class PasswordConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        // RFC 9106의 메모리 절약형 권장 구성을 따름
        //
        return new Argon2PasswordEncoder(
                16,
                32,
                4,
                64 * 1024,  //KiB 단위, 총 64MiB
                3
        );
    }
}
