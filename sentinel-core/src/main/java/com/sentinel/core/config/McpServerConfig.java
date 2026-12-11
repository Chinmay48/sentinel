package com.sentinel.core.config;

import com.sentinel.core.mcp.SentinelInvestigationTools;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class McpServerConfig {

    @Bean
    public ToolCallbackProvider sentinelToolCallbackProvider(SentinelInvestigationTools investigationTools) {
        return MethodToolCallbackProvider.builder()
                .toolObjects(investigationTools)
                .build();
    }
}