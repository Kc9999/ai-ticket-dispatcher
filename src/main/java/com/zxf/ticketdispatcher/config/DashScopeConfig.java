package com.zxf.ticketdispatcher.config;

import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.openai.OpenAiChatModel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

@Slf4j
@Configuration
public class DashScopeConfig {

    /**
     * 百炼 OpenAI 兼容端点（Chat Completions）.
     */
    private static final String BASE_URL = "https://dashscope.aliyuncs.com/compatible-mode/v1";

    /**
     * 从环境变量 DASHSCOPE_API_KEY 读取 API 密钥.
     * Spring 的 ${} 不支持 ENV_VAR 大写时直接注入，这里用 @Value 配合 default 读取.
     */
    @Value("${DASHSCOPE_API_KEY:#{systemEnvironment['DASHSCOPE_API_KEY']}}")
    private String apiKey;

    @Bean
    public ChatModel dashScopeChatModel() {
        if (apiKey == null || apiKey.isBlank()) {
            log.error("DASHSCOPE_API_KEY 未设置，请在环境变量中配置");
            throw new IllegalStateException("DASHSCOPE_API_KEY 未设置");
        }

        log.info("初始化 DashScope ChatLanguageModel, baseUrl={}, model=qwen-plus, timeout=60s", BASE_URL);

        return OpenAiChatModel.builder()
                .apiKey(apiKey)
                .modelName("qwen-plus")
                .baseUrl(BASE_URL)
                .temperature(0.3)
                .maxTokens(2048)
                .timeout(Duration.ofSeconds(60))
                .logRequests(true)
                .logResponses(true)
                .build();
    }
}
