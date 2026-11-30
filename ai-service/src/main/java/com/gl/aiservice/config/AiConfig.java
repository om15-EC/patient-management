package com.gl.aiservice.config;

import org.springframework.context.annotation.*;

@Configuration
public class AiConfig {
    @Bean
    org.springframework.ai.tool.execution.ToolExecutionExceptionProcessor toolExecutionExceptionProcessor() {
        // Abort on tool failure rather than feeding errors back into an unbounded model loop.
        return org.springframework.ai.tool.execution.DefaultToolExecutionExceptionProcessor.builder()
                .alwaysThrow(true).build();
    }

}
