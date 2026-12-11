package com.ecops.infrastructure.llm;

import com.ecops.config.DeepSeekProperties;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * DeepSeek 兼容 API 的 HTTP 客户端。
 * <p>只负责把 System Prompt 与 User Prompt 发送给模型并返回纯文本内容；
 * 不启用 Function Calling，不解析业务 JSON。结构化 JSON 的提取与校验由
 * {@link AgentJsonParser} 完成。</p>
 */
@Component
public class DeepSeekClient {

    private static final Logger log = LoggerFactory.getLogger(DeepSeekClient.class);

    private final DeepSeekProperties properties;
    private final ObjectMapper objectMapper;
    private final RestClient restClient;

    @Autowired
    public DeepSeekClient(DeepSeekProperties properties, ObjectMapper objectMapper) {
        this(properties, objectMapper, buildRestClient(properties));
    }

    /**
     * 供单元测试注入自定义 RestClient。
     */
    DeepSeekClient(DeepSeekProperties properties, ObjectMapper objectMapper, RestClient restClient) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.restClient = restClient;
    }

    /**
     * 调用 DeepSeek Chat Completions，返回模型输出的纯文本。
     *
     * @param systemPrompt 系统提示词，调用方应包含 {@link AgentJsonParser#JSON_OUTPUT_CONTRACT}
     * @param userPrompt   用户提示词
     * @return 模型返回的纯文本内容
     */
    public String chat(String systemPrompt, String userPrompt) {
        if (systemPrompt == null || systemPrompt.isBlank()) {
            throw new IllegalArgumentException("systemPrompt 不能为空");
        }
        if (userPrompt == null || userPrompt.isBlank()) {
            throw new IllegalArgumentException("userPrompt 不能为空");
        }
        if (normalize(properties.getApiKey()).isBlank()) {
            throw new IllegalStateException("DeepSeek API Key 未配置，请设置 DEEPSEEK_API_KEY 或 deepseek.api-key");
        }

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", normalizeModel(properties.getModel()));
        body.put("messages", List.of(
                Map.of("role", "system", "content", systemPrompt),
                Map.of("role", "user", "content", userPrompt)));
        body.put("stream", false);
        body.put("temperature", 0.2);

        String responseBody;
        try {
            responseBody = restClient.post()
                    .uri("/chat/completions")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(String.class);
        } catch (RestClientException e) {
            throw new IllegalStateException("DeepSeek 调用失败: " + e.getMessage(), e);
        }

        if (responseBody == null || responseBody.isBlank()) {
            throw new IllegalStateException("DeepSeek 返回为空");
        }
        try {
            JsonNode root = objectMapper.readTree(responseBody);
            JsonNode content = root.path("choices").path(0).path("message").path("content");
            if (!content.isTextual() || content.asText().isBlank()) {
                throw new IllegalStateException("DeepSeek 返回缺少 choices[0].message.content");
            }
            log.debug("DeepSeek 调用成功, model={}, 返回字符数={}",
                    properties.getModel(), content.asText().length());
            return content.asText();
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("DeepSeek 返回不是合法 JSON", e);
        }
    }

    private static RestClient buildRestClient(DeepSeekProperties properties) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(properties.getConnectTimeoutMs());
        requestFactory.setReadTimeout(properties.getReadTimeoutMs());
        return RestClient.builder()
                .baseUrl(normalizeBaseUrl(properties.getBaseUrl()))
                .requestFactory(requestFactory)
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + normalize(properties.getApiKey()))
                .build();
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim();
    }

    private static String normalizeBaseUrl(String value) {
        String baseUrl = normalize(value);
        if (baseUrl.isBlank()) {
            return "https://api.deepseek.com";
        }
        while (baseUrl.endsWith("/")) {
            baseUrl = baseUrl.substring(0, baseUrl.length() - 1);
        }
        return baseUrl;
    }

    private static String normalizeModel(String value) {
        String model = normalize(value);
        return model.isBlank() ? "deepseek-chat" : model;
    }
}
