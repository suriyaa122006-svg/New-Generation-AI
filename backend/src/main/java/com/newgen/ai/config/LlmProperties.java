package com.newgen.ai.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConfigurationProperties(prefix = "app.llm")
public class LlmProperties {

    private ProviderConfig gemini = new ProviderConfig("gemini-3.5-flash-lite");
    private ProviderConfig openai = new ProviderConfig("gpt-4o-mini");
    private ProviderConfig anthropic = new ProviderConfig("claude-3-5-sonnet-latest");
    private int maxContextMessages = 12;
    private int maxRetries = 2;
    private int connectTimeoutSeconds = 15;
    private int readTimeoutSeconds = 45;
    private int streamTimeoutSeconds = 90;

    public ProviderConfig getGemini() { return gemini; }
    public void setGemini(ProviderConfig gemini) { this.gemini = gemini; }
    public ProviderConfig getOpenai() { return openai; }
    public void setOpenai(ProviderConfig openai) { this.openai = openai; }
    public ProviderConfig getAnthropic() { return anthropic; }
    public void setAnthropic(ProviderConfig anthropic) { this.anthropic = anthropic; }
    public int getMaxContextMessages() { return maxContextMessages; }
    public void setMaxContextMessages(int maxContextMessages) { this.maxContextMessages = maxContextMessages; }
    public int getMaxRetries() { return maxRetries; }
    public void setMaxRetries(int maxRetries) { this.maxRetries = maxRetries; }
    public int getConnectTimeoutSeconds() { return connectTimeoutSeconds; }
    public void setConnectTimeoutSeconds(int connectTimeoutSeconds) { this.connectTimeoutSeconds = connectTimeoutSeconds; }
    public int getReadTimeoutSeconds() { return readTimeoutSeconds; }
    public void setReadTimeoutSeconds(int readTimeoutSeconds) { this.readTimeoutSeconds = readTimeoutSeconds; }
    public int getStreamTimeoutSeconds() { return streamTimeoutSeconds; }
    public void setStreamTimeoutSeconds(int streamTimeoutSeconds) { this.streamTimeoutSeconds = streamTimeoutSeconds; }

    public static class ProviderConfig {
        private String apiKey = "";
        private String defaultModel;

        public ProviderConfig() {}
        public ProviderConfig(String defaultModel) {
            this.defaultModel = defaultModel;
        }

        public String getApiKey() { return apiKey; }
        public void setApiKey(String apiKey) { this.apiKey = apiKey; }
        public String getDefaultModel() { return defaultModel; }
        public void setDefaultModel(String defaultModel) { this.defaultModel = defaultModel; }
        public boolean isConfigured() { return apiKey != null && !apiKey.isBlank(); }
    }
}
