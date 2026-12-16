package com.newgen.ai.llm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.newgen.ai.config.LlmProperties;
import com.newgen.ai.entity.ChatMessage;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.util.List;
import java.util.Objects;

@Component
@Order(3)
public class AnthropicProviderClient implements LlmProviderClient {

    private static final String URL = "https://api.anthropic.com/v1/messages";
    private static final List<String> MODELS = List.of("claude-3-5-sonnet-latest", "claude-3-5-haiku-latest");

    private final LlmProperties properties;
    private final ObjectMapper mapper;
    private final RestClient restClient;

    public AnthropicProviderClient(LlmProperties properties, ObjectMapper mapper) {
        this.properties = properties;
        this.mapper = mapper;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(15000);
        factory.setReadTimeout(45000);
        this.restClient = RestClient.builder().requestFactory(factory).build();
    }

    @Override
    public String getProviderKey() {
        return "anthropic";
    }

    @Override
    public String getDisplayName() {
        return "Anthropic Claude";
    }

    @Override
    public String getDefaultModel() {
        String configured = properties.getAnthropic().getDefaultModel();
        return (configured == null || configured.isBlank()) ? "claude-3-5-sonnet-latest" : configured.trim();
    }

    @Override
    public boolean isConfigured() {
        return properties.getAnthropic().isConfigured();
    }

    @Override
    public String getConfigurationHint() {
        return isConfigured()
                ? "ANTHROPIC_API_KEY is configured."
                : "ANTHROPIC_API_KEY is not set. Add it to your .env file or environment variables to enable Claude models.";
    }

    @Override
    public List<String> getSupportedModels() {
        return MODELS;
    }

    @Override
    public String generateReply(List<ChatMessage> history, String prompt, String systemInstruction, String model) {
        if (!isConfigured()) {
            throw new LlmProviderException(getConfigurationHint(), 503, true);
        }

        String targetModel = (model != null && !model.isBlank()) ? model.trim() : getDefaultModel();
        ObjectNode body = mapper.createObjectNode();
        body.put("model", targetModel);
        body.put("max_tokens", 2048);
        if (systemInstruction != null && !systemInstruction.isBlank()) {
            body.put("system", systemInstruction);
        }

        ArrayNode messages = body.putArray("messages");
        if (history != null) {
            for (ChatMessage msg : history) {
                if (msg.getContent() == null || msg.getContent().isBlank()) continue;
                ObjectNode m = messages.addObject();
                m.put("role", "assistant".equalsIgnoreCase(msg.getRole()) ? "assistant" : "user");
                m.put("content", msg.getContent());
            }
        }
        ObjectNode userMsg = messages.addObject();
        userMsg.put("role", "user");
        userMsg.put("content", prompt);

        try {
            JsonNode response = restClient.post()
                    .uri(URL)
                    .header("x-api-key", properties.getAnthropic().getApiKey().trim())
                    .header("anthropic-version", "2023-06-01")
                    .contentType(Objects.requireNonNull(MediaType.APPLICATION_JSON))
                    .body(Objects.requireNonNull(body))
                    .retrieve()
                    .body(JsonNode.class);

            JsonNode text = response == null ? null : response.path("content").path(0).path("text");
            if (text == null || text.isMissingNode() || text.asText().isBlank()) {
                throw new LlmProviderException("Anthropic returned an empty response.", 502, false);
            }
            return text.asText();
        } catch (RestClientResponseException ex) {
            throw new LlmProviderException(
                    "Anthropic API error (" + ex.getStatusCode().value() + "): " + extractError(ex.getResponseBodyAsString()),
                    502,
                    false,
                    ex
            );
        } catch (LlmProviderException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new LlmProviderException("Could not reach Anthropic API.", 502, false, ex);
        }
    }

    private String extractError(String responseBody) {
        try {
            JsonNode node = mapper.readTree(responseBody);
            String msg = node.path("error").path("message").asText("");
            if (!msg.isBlank()) return msg;
        } catch (Exception ignored) {
        }
        return "Request rejected by Anthropic API.";
    }
}
