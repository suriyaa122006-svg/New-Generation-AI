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
@Order(2)
public class OpenAiProviderClient implements LlmProviderClient {

    private static final String URL = "https://api.openai.com/v1/chat/completions";
    private static final List<String> MODELS = List.of("gpt-4o-mini", "gpt-4o");

    private final LlmProperties properties;
    private final ObjectMapper mapper;
    private final RestClient restClient;

    public OpenAiProviderClient(LlmProperties properties, ObjectMapper mapper) {
        this.properties = properties;
        this.mapper = mapper;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(15000);
        factory.setReadTimeout(45000);
        this.restClient = RestClient.builder().requestFactory(factory).build();
    }

    @Override
    public String getProviderKey() {
        return "openai";
    }

    @Override
    public String getDisplayName() {
        return "OpenAI";
    }

    @Override
    public String getDefaultModel() {
        String configured = properties.getOpenai().getDefaultModel();
        return (configured == null || configured.isBlank()) ? "gpt-4o-mini" : configured.trim();
    }

    @Override
    public boolean isConfigured() {
        return properties.getOpenai().isConfigured();
    }

    @Override
    public String getConfigurationHint() {
        return isConfigured()
                ? "OPENAI_API_KEY is configured."
                : "OPENAI_API_KEY is not set. Add it to your .env file or environment variables to enable OpenAI models.";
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
        ArrayNode messages = body.putArray("messages");

        if (systemInstruction != null && !systemInstruction.isBlank()) {
            ObjectNode sys = messages.addObject();
            sys.put("role", "system");
            sys.put("content", systemInstruction);
        }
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
                    .header("Authorization", "Bearer " + properties.getOpenai().getApiKey().trim())
                    .contentType(Objects.requireNonNull(MediaType.APPLICATION_JSON))
                    .body(Objects.requireNonNull(body))
                    .retrieve()
                    .body(JsonNode.class);

            JsonNode content = response == null ? null
                    : response.path("choices").path(0).path("message").path("content");
            if (content == null || content.isMissingNode() || content.asText().isBlank()) {
                throw new LlmProviderException("OpenAI returned an empty response.", 502, false);
            }
            return content.asText();
        } catch (RestClientResponseException ex) {
            throw new LlmProviderException(
                    "OpenAI API error (" + ex.getStatusCode().value() + "): " + extractError(ex.getResponseBodyAsString()),
                    502,
                    false,
                    ex
            );
        } catch (LlmProviderException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new LlmProviderException("Could not reach OpenAI API.", 502, false, ex);
        }
    }

    private String extractError(String responseBody) {
        try {
            JsonNode node = mapper.readTree(responseBody);
            String msg = node.path("error").path("message").asText("");
            if (!msg.isBlank()) return msg;
        } catch (Exception ignored) {
        }
        return "Request rejected by OpenAI API.";
    }
}
