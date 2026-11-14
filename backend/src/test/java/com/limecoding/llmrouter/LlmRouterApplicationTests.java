package com.limecoding.llmrouter;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import com.limecoding.llmrouter.support.PostgresTestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
@Import(PostgresTestConfiguration.class)
class LlmRouterApplicationTests {

    @Test
    void contextLoads() {
    }

}
