package com.gl.aiservice.config;

import org.springframework.ai.model.openai.autoconfigure.OpenAiConnectionProperties;
import org.springframework.ai.model.openai.autoconfigure.OpenAiEmbeddingProperties;
import org.junit.jupiter.api.Test;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

import static org.assertj.core.api.Assertions.assertThat;

class OpenAiConfigTest {
    @Test
    void bootResolvesCredentialsAndModelBeforeCreatingTheChatClient() {
        // Verify actual Boot provider selection and environment placeholders without API calls.
        var application = new SpringApplication(TestConfiguration.class);
        application.setWebApplicationType(WebApplicationType.NONE);

        try (var context = application.run(
                "--spring.config.location=classpath:/application.yml",
                "--OPENAI_API_KEY=test-key-not-a-real-credential",
                "--OPENAI_CHAT_MODEL=test-model",
                "--spring.cloud.consul.enabled=false",
                "--management.tracing.enabled=false",
                "--spring.main.banner-mode=off")) {
            assertThat(context.getBean(OpenAiConnectionProperties.class).getApiKey())
                    .isEqualTo("test-key-not-a-real-credential");
            assertThat(context.getBean(OpenAiEmbeddingProperties.class).getOptions().getDimensions())
                    .isEqualTo(768);
            var options = context.getBean(OpenAiChatModel.class).getDefaultOptions();
            assertThat(options.getModel()).isEqualTo("test-model");
            assertThat(options.getTemperature()).isEqualTo(0.2);
            assertThat(options.getMaxTokens()).isEqualTo(2048);
        }
    }

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration(excludeName = {
            "org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration",
            "org.springframework.boot.autoconfigure.flyway.FlywayAutoConfiguration",
            "org.springframework.ai.vectorstore.pgvector.autoconfigure.PgVectorStoreAutoConfiguration"
    })
    @Import({AiConfig.class, ClientConfig.class})
    static class TestConfiguration {
    }
}
