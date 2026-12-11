package com.ecops.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * DeepSeek 兼容 API 配置。
 * <p>真实 API Key 通过环境变量 {@code DEEPSEEK_API_KEY} 或本地被忽略的
 * {@code application-local.yml} 注入，禁止提交到仓库。</p>
 */
@Component
@ConfigurationProperties(prefix = "deepseek")
public class DeepSeekProperties {

    /**
     * API 基础地址。
     */
    private String baseUrl = "https://api.deepseek.com";

    /**
     * API Key，未配置时调用将抛出明确异常。
     */
    private String apiKey = "";

    /**
     * 模型名称。
     */
    private String model = "deepseek-chat";

    /**
     * 连接超时（毫秒）。
     */
    private int connectTimeoutMs = 5000;

    /**
     * 读取超时（毫秒）。
     */
    private int readTimeoutMs = 30000;

    public String getBaseUrl() {
        return baseUrl;
    }

    public void setBaseUrl(String baseUrl) {
        this.baseUrl = baseUrl;
    }

    public String getApiKey() {
        return apiKey;
    }

    public void setApiKey(String apiKey) {
        this.apiKey = apiKey;
    }

    public String getModel() {
        return model;
    }

    public void setModel(String model) {
        this.model = model;
    }

    public int getConnectTimeoutMs() {
        return connectTimeoutMs;
    }

    public void setConnectTimeoutMs(int connectTimeoutMs) {
        this.connectTimeoutMs = connectTimeoutMs;
    }

    public int getReadTimeoutMs() {
        return readTimeoutMs;
    }

    public void setReadTimeoutMs(int readTimeoutMs) {
        this.readTimeoutMs = readTimeoutMs;
    }
}
