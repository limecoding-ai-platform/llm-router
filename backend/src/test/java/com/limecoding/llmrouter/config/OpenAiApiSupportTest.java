package com.limecoding.llmrouter.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.limecoding.llmrouter.config.properties.OpenAiProperties;
import com.limecoding.llmrouter.core.model.ApiType;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;
import java.util.Map;
import java.util.Set;

class OpenAiApiSupportTest {
    @Test void bindsBothApisAndDefaultsLegacyModelsToChat() {
        var source = new MapConfigurationPropertySource(Map.of("model.id", "test", "model.max-tokens-param", "max_tokens",
                "model.supported-apis[0]", "chat_completions", "model.supported-apis[1]", "responses"));
        var both = new Binder(source).bind("model", OpenAiProperties.Model.class).get();
        assertThat(both.supportedApis()).isEqualTo(Set.of(ApiType.CHAT_COMPLETIONS, ApiType.RESPONSES));
        var legacy = new Binder(new MapConfigurationPropertySource(Map.of("model.id", "test", "model.max-tokens-param", "max_tokens")))
                .bind("model", OpenAiProperties.Model.class).get();
        assertThat(legacy.supportedApis()).isEqualTo(Set.of(ApiType.CHAT_COMPLETIONS));
    }

    @Test void responsesOnlyNeedsNoChatTokenDialectButChatDoes() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            var responses = new Binder(new MapConfigurationPropertySource(Map.of("model.id", "test", "model.supported-apis[0]", "responses")))
                    .bind("model", OpenAiProperties.Model.class).get();
            assertThat(validator.validate(responses).isEmpty()).isTrue();
            var chat = new Binder(new MapConfigurationPropertySource(Map.of("model.id", "test")))
                    .bind("model", OpenAiProperties.Model.class).get();
            assertThat(validator.validate(chat).isEmpty()).isFalse();
        }
    }
}
