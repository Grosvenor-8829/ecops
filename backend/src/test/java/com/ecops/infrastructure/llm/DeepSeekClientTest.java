package com.ecops.infrastructure.llm;

import com.ecops.config.DeepSeekProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * DeepSeekClient 单元测试：验证请求体不含 Function Calling，且能提取消息内容。
 */
class DeepSeekClientTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void shouldSendPromptsAndReturnContentWithoutFunctionCalling() throws Exception {
        DeepSeekProperties properties = properties("test-key");
        RestClient.Builder builder = RestClient.builder()
                .baseUrl(properties.getBaseUrl())
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + properties.getApiKey());
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        DeepSeekClient client = new DeepSeekClient(properties, objectMapper, builder.build());

        String content = "```json\n{\"action\":\"MANUAL_CHECK\",\"params\":{},\"reason\":\"x\"}\n```";
        Map<String, Object> response = Map.of(
                "choices", List.of(Map.of("message", Map.of("content", content))));

        server.expect(requestTo("https://api.deepseek.com/chat/completions"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer test-key"))
                .andExpect(jsonPath("$.model").value("deepseek-chat"))
                .andExpect(jsonPath("$.messages[0].role").value("system"))
                .andExpect(jsonPath("$.messages[0].content").value("system prompt"))
                .andExpect(jsonPath("$.messages[1].role").value("user"))
                .andExpect(jsonPath("$.messages[1].content").value("user prompt"))
                .andExpect(jsonPath("$.tools").doesNotExist())
                .andExpect(jsonPath("$.functions").doesNotExist())
                .andRespond(withSuccess(objectMapper.writeValueAsString(response), MediaType.APPLICATION_JSON));

        String actual = client.chat("system prompt", "user prompt");

        assertEquals(content, actual);
        server.verify();
    }

    @Test
    void shouldRejectMissingApiKeyBeforeSendingRequest() {
        DeepSeekProperties properties = properties("");
        DeepSeekClient client = new DeepSeekClient(properties, objectMapper, RestClient.create());

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> client.chat("system prompt", "user prompt"));

        assertTrue(exception.getMessage().contains("API Key"));
    }

    @Test
    void shouldRejectBlankPrompts() {
        DeepSeekProperties properties = properties("test-key");
        DeepSeekClient client = new DeepSeekClient(properties, objectMapper, RestClient.create());

        assertThrows(IllegalArgumentException.class, () -> client.chat("", "user prompt"));
        assertThrows(IllegalArgumentException.class, () -> client.chat("system prompt", " "));
    }

    private DeepSeekProperties properties(String apiKey) {
        DeepSeekProperties properties = new DeepSeekProperties();
        properties.setBaseUrl("https://api.deepseek.com");
        properties.setApiKey(apiKey);
        properties.setModel("deepseek-chat");
        properties.setConnectTimeoutMs(1000);
        properties.setReadTimeoutMs(1000);
        return properties;
    }
}
