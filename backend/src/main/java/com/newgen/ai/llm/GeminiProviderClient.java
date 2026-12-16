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

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

@Component
@Order(1)
public class GeminiProviderClient implements LlmProviderClient {

    private static final String BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models/";
    private static final String DEFAULT_MODEL = "gemini-3.5-flash-lite";
    private static final int MAX_ATTEMPTS_CAP = 3;
    private static final List<String> MODELS = List.of(
            "gemini-3.5-flash-lite",
            "gemini-3.5-flash",
            "gemini-3.8-flash",
            "gemini-pro-latest"
    );

    private final LlmProperties properties;
    private final ObjectMapper mapper;
    private final RestClient restClient;
    private final String baseUrl;

    @org.springframework.beans.factory.annotation.Autowired
    public GeminiProviderClient(LlmProperties properties, ObjectMapper mapper) {
        this(properties, mapper, BASE_URL);
    }

    GeminiProviderClient(LlmProperties properties, ObjectMapper mapper, String baseUrl) {
        this.properties = properties;
        this.mapper = mapper;
        this.baseUrl = baseUrl;
        int connectSec = Math.max(1, properties.getConnectTimeoutSeconds());
        int readSec = Math.max(1, properties.getReadTimeoutSeconds());
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(connectSec * 1000);
        factory.setReadTimeout(readSec * 1000);
        this.restClient = RestClient.builder().requestFactory(factory).build();
    }

    @Override
    public String getProviderKey() {
        return "gemini";
    }

    @Override
    public String getDisplayName() {
        return "Google Gemini";
    }

    @Override
    public String getDefaultModel() {
        String configured = properties.getGemini().getDefaultModel();
        return normalizeModel(configured);
    }

    @Override
    public boolean isConfigured() {
        return properties.getGemini().isConfigured();
    }

    @Override
    public String getConfigurationHint() {
        return isConfigured()
                ? "GEMINI_API_KEY is configured."
                : "GEMINI_API_KEY is not set. Add it to your .env file or Windows environment variables and restart the backend.";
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

        String targetModel = resolveModel(model);
        ObjectNode body = buildRequestBody(history, prompt, systemInstruction);
        String url = baseUrl + targetModel + ":generateContent?key=" + properties.getGemini().getApiKey().trim();

        int maxAttempts = Math.min(MAX_ATTEMPTS_CAP, Math.max(1, properties.getMaxRetries() + 1));
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                JsonNode response = restClient.post()
                        .uri(url)
                        .contentType(Objects.requireNonNull(MediaType.APPLICATION_JSON))
                        .body(Objects.requireNonNull(body))
                        .retrieve()
                        .body(JsonNode.class);

                return extractText(response);
            } catch (RestClientResponseException ex) {
                int code = ex.getStatusCode().value();
                String apiMsg = extractErrorMessage(ex.getResponseBodyAsString());
                if (isRetryable(code) && attempt < maxAttempts) {
                    sleepBackoff(attempt);
                    continue;
                }
                throw new LlmProviderException(
                        friendlyStatusMessage(code, apiMsg),
                        code == 429 || code == 503 ? 503 : 502,
                        false,
                        ex
                );
            } catch (LlmProviderException ex) {
                throw ex;
            } catch (Exception ex) {
                if (attempt < maxAttempts) {
                    sleepBackoff(attempt);
                    continue;
                }
                throw new LlmProviderException(
                        friendlyNetworkMessage(ex),
                        502,
                        false,
                        ex
                );
            }
        }
        throw new LlmProviderException("Google Gemini is temporarily unavailable after retries. Please try again.", 503, false);
    }

    @Override
    public void streamReply(
            List<ChatMessage> history,
            String prompt,
            String systemInstruction,
            String model,
            Consumer<String> onChunk
    ) {
        if (!isConfigured()) {
            throw new LlmProviderException(getConfigurationHint(), 503, true);
        }

        String targetModel = resolveModel(model);
        ObjectNode body = buildRequestBody(history, prompt, systemInstruction);
        String url = baseUrl + targetModel + ":streamGenerateContent?alt=sse&key=" + properties.getGemini().getApiKey().trim();

        String json;
        try {
            json = mapper.writeValueAsString(body);
        } catch (Exception ex) {
            throw new LlmProviderException("Failed to serialize Gemini request payload.", 400, false, ex);
        }

        int connectTimeoutMs = Math.max(1, properties.getConnectTimeoutSeconds()) * 1000;
        int streamReadTimeoutMs = Math.max(1, properties.getStreamTimeoutSeconds()) * 1000;
        int maxAttempts = Math.min(MAX_ATTEMPTS_CAP, Math.max(1, properties.getMaxRetries() + 1));

        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            boolean emitted = false;
            HttpURLConnection conn = null;
            try {
                conn = (HttpURLConnection) new URL(url).openConnection();
                conn.setRequestMethod("POST");
                conn.setConnectTimeout(connectTimeoutMs);
                conn.setReadTimeout(streamReadTimeoutMs);
                conn.setDoOutput(true);
                conn.setRequestProperty("Content-Type", "application/json");
                conn.setRequestProperty("Accept", "text/event-stream");

                byte[] payloadBytes = json.getBytes(StandardCharsets.UTF_8);
                try (OutputStream os = conn.getOutputStream()) {
                    os.write(payloadBytes);
                }

                int statusCode = conn.getResponseCode();
                if (statusCode >= 400) {
                    String errBody = "";
                    InputStream errStream = conn.getErrorStream();
                    if (errStream != null) {
                        try (InputStream es = errStream) {
                            errBody = new String(es.readAllBytes(), StandardCharsets.UTF_8);
                        }
                    }
                    String apiMsg = extractErrorMessage(errBody);
                    if (isRetryable(statusCode) && attempt < maxAttempts) {
                        sleepBackoff(attempt);
                        continue;
                    }
                    throw new LlmProviderException(
                            friendlyStatusMessage(statusCode, apiMsg),
                            statusCode == 429 || statusCode == 503 ? 503 : 502,
                            false
                    );
                }

                try (InputStream bodyStream = conn.getInputStream();
                     BufferedReader reader = new BufferedReader(new InputStreamReader(bodyStream, StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        if (!line.startsWith("data:")) continue;
                        String payload = line.substring(5).trim();
                        if (payload.isEmpty() || "[DONE]".equals(payload)) continue;
                        JsonNode node = mapper.readTree(payload);
                        String chunk = extractOptionalText(node);
                        if (chunk != null && !chunk.isEmpty()) {
                            emitted = true;
                            onChunk.accept(chunk);
                        }
                    }
                }

                if (!emitted) {
                    if (attempt < maxAttempts) {
                        sleepBackoff(attempt);
                        continue;
                    }
                    throw new LlmProviderException("Google Gemini returned an empty stream response. Please try again.", 502, false);
                }
                return;
            } catch (LlmProviderException ex) {
                throw ex;
            } catch (HttpTimeoutException | SocketTimeoutException ex) {
                if (!emitted && attempt < maxAttempts) {
                    sleepBackoff(attempt);
                    continue;
                }
                throw new LlmProviderException(
                        "Google Gemini timed out while streaming a response. Please try again or switch to a faster model.",
                        504,
                        false,
                        ex
                );
            } catch (IOException ex) {
                if (!emitted && attempt < maxAttempts) {
                    sleepBackoff(attempt);
                    continue;
                }
                throw new LlmProviderException(friendlyNetworkMessage(ex), 502, false, ex);
            } catch (Exception ex) {
                if (!emitted && attempt < maxAttempts) {
                    sleepBackoff(attempt);
                    continue;
                }
                throw new LlmProviderException("Gemini streaming failed: " + sanitize(ex.getMessage()), 502, false, ex);
            } finally {
                if (conn != null) {
                    conn.disconnect();
                }
            }
        }
    }

    private ObjectNode buildRequestBody(List<ChatMessage> history, String prompt, String systemInstruction) {
        ObjectNode body = mapper.createObjectNode();
        if (systemInstruction != null && !systemInstruction.isBlank()) {
            ObjectNode sys = body.putObject("systemInstruction");
            sys.putArray("parts").addObject().put("text", systemInstruction);
        }

        ArrayNode contents = body.putArray("contents");
        if (history != null) {
            for (ChatMessage msg : history) {
                if (msg.getContent() == null || msg.getContent().isBlank()) continue;
                String role = "assistant".equalsIgnoreCase(msg.getRole()) ? "model" : "user";
                ObjectNode item = contents.addObject();
                item.put("role", role);
                item.putArray("parts").addObject().put("text", msg.getContent());
            }
        }

        ObjectNode current = contents.addObject();
        current.put("role", "user");
        current.putArray("parts").addObject().put("text", prompt);

        ObjectNode genConfig = body.putObject("generationConfig");
        genConfig.put("temperature", 0.7);
        genConfig.put("maxOutputTokens", 2048);
        return body;
    }

    private String resolveModel(String requested) {
        if (requested != null && !requested.isBlank()) {
            return normalizeModel(requested);
        }
        return getDefaultModel();
    }

    private String normalizeModel(String candidate) {
        if (candidate == null || candidate.isBlank()) {
            return DEFAULT_MODEL;
        }
        String trimmed = candidate.trim();
        return switch (trimmed) {
            case "gemini-2.0-flash", "gemini-2.0-flash-lite", "gemini-2.5-flash", "gemini-2.5-flash-lite" -> DEFAULT_MODEL;
            case "gemini-1.5-pro" -> "gemini-pro-latest";
            default -> trimmed;
        };
    }

    private String extractText(JsonNode response) {
        String text = extractOptionalText(response);
        if (text == null || text.isBlank()) {
            throw new LlmProviderException("Google Gemini returned an empty response. Please try again.", 502, false);
        }
        return text;
    }

    private String extractOptionalText(JsonNode response) {
        if (response == null) return null;
        JsonNode parts = response.path("candidates").path(0).path("content").path("parts");
        if (!parts.isArray() || parts.isEmpty()) return null;
        StringBuilder sb = new StringBuilder();
        for (JsonNode part : parts) {
            JsonNode text = part.path("text");
            if (!text.isMissingNode() && !text.isNull()) {
                sb.append(text.asText());
            }
        }
        return sb.toString();
    }

    private String extractErrorMessage(String responseBody) {
        try {
            JsonNode node = mapper.readTree(responseBody);
            String msg = node.path("error").path("message").asText("");
            if (!msg.isBlank()) return sanitize(msg);
        } catch (Exception ignored) {
        }
        return "Request rejected by Gemini API.";
    }

    private boolean isRetryable(int statusCode) {
        return statusCode == 429 || statusCode == 500 || statusCode == 502 || statusCode == 503 || statusCode == 504;
    }

    private String friendlyStatusMessage(int code, String apiMsg) {
        if (code == 429) {
            return "Google Gemini rate limit reached (429). Please wait a moment and try again.";
        }
        if (code == 503) {
            return "Google Gemini is temporarily unavailable (503). Please try again shortly.";
        }
        if (code == 401 || code == 403) {
            return "Google Gemini rejected the API key (" + code + "). Check GEMINI_API_KEY in your .env file.";
        }
        return "Gemini API error (" + code + "): " + apiMsg;
    }

    private String friendlyNetworkMessage(Throwable ex) {
        if (ex instanceof HttpTimeoutException || ex instanceof SocketTimeoutException
                || (ex.getCause() instanceof SocketTimeoutException)) {
            return "Google Gemini took too long to respond. Please try again in a moment.";
        }
        return "Could not reach Google Gemini right now. Check your internet connection and try again.";
    }

    private void sleepBackoff(int attempt) {
        try {
            long delayMs = 1000L * (1L << Math.max(0, attempt - 1));
            Thread.sleep(Math.min(delayMs, 4000L));
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
        }
    }

    private String sanitize(String message) {
        if (message == null) return "Unknown error";
        String key = properties.getGemini().getApiKey();
        if (key != null && !key.isBlank()) {
            return message.replace(key, "[REDACTED]");
        }
        return message;
    }
}
