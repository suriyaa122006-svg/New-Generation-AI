package com.newgen.ai.llm;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.newgen.ai.config.LlmProperties;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class GeminiStreamingTests {

    @Test
    void streamRetriesOnTransient503AndSucceedsSafely() throws Exception {
        AtomicInteger attempts = new AtomicInteger(0);
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/models/", exchange -> {
            int attempt = attempts.incrementAndGet();
            if (attempt == 1) {
                byte[] err = "{\"error\":{\"message\":\"Service overloaded\"}}".getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(503, err.length);
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(err);
                }
                return;
            }
            String sse = "data: {\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"Hello \"}]}}]}\n\n"
                    + "data: {\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"world!\"}]}}]}\n\n";
            byte[] bytes = sse.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "text/event-stream");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });
        server.start();

        try {
            LlmProperties props = new LlmProperties();
            props.getGemini().setApiKey("secret-test-key-xyz");
            props.setMaxRetries(2);
            props.setStreamTimeoutSeconds(5);

            String baseUrl = "http://127.0.0.1:" + server.getAddress().getPort() + "/models/";
            GeminiProviderClient client = new GeminiProviderClient(props, new ObjectMapper(), baseUrl);

            StringBuilder out = new StringBuilder();
            client.streamReply(List.of(), "hi", null, "gemini-3.5-flash-lite", out::append);

            assertEquals(2, attempts.get());
            assertEquals("Hello world!", out.toString());
        } finally {
            server.stop(0);
        }
    }

    @Test
    void streamCapsAtThreeAttemptsOn429AndDoesNotLeakApiKey() throws Exception {
        AtomicInteger attempts = new AtomicInteger(0);
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/models/", exchange -> {
            attempts.incrementAndGet();
            byte[] err = "{\"error\":{\"message\":\"Quota exceeded\"}}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(429, err.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(err);
            }
        });
        server.start();

        try {
            LlmProperties props = new LlmProperties();
            props.getGemini().setApiKey("secret-test-key-xyz");
            props.setMaxRetries(5);
            props.setStreamTimeoutSeconds(5);

            String baseUrl = "http://127.0.0.1:" + server.getAddress().getPort() + "/models/";
            GeminiProviderClient client = new GeminiProviderClient(props, new ObjectMapper(), baseUrl);

            LlmProviderException ex = assertThrows(LlmProviderException.class, () ->
                    client.streamReply(List.of(), "hi", null, "gemini-3.5-flash-lite", s -> {}));

            assertEquals(3, attempts.get());
            assertEquals(503, ex.getStatusCode());
            assertTrue(ex.getMessage().contains("429"));
            assertFalse(ex.getMessage().contains("secret-test-key-xyz"));
        } finally {
            server.stop(0);
        }
    }

    @Test
    void streamDoesNotRetryAfterPartialChunkEmittedAndHandlesTimeout() throws Exception {
        AtomicInteger attempts = new AtomicInteger(0);
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/models/", exchange -> {
            attempts.incrementAndGet();
            byte[] first = "data: {\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"Partial\"}]}}]}\n\n".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "text/event-stream");
            exchange.sendResponseHeaders(200, 0);
            OutputStream os = exchange.getResponseBody();
            os.write(first);
            os.flush();
            try {
                Thread.sleep(2500);
            } catch (InterruptedException ignored) {
            }
            os.close();
        });
        server.start();

        try {
            LlmProperties props = new LlmProperties();
            props.getGemini().setApiKey("secret-test-key-xyz");
            props.setMaxRetries(2);
            props.setStreamTimeoutSeconds(1);

            String baseUrl = "http://127.0.0.1:" + server.getAddress().getPort() + "/models/";
            GeminiProviderClient client = new GeminiProviderClient(props, new ObjectMapper(), baseUrl);

            StringBuilder partial = new StringBuilder();
            LlmProviderException ex = assertThrows(LlmProviderException.class, () ->
                    client.streamReply(List.of(), "hi", null, "gemini-3.5-flash-lite", partial::append));

            assertEquals(1, attempts.get());
            assertEquals("Partial", partial.toString());
            assertTrue(ex.getMessage().toLowerCase().contains("timed out") || ex.getMessage().toLowerCase().contains("streaming"));
            assertFalse(ex.getMessage().contains("secret-test-key-xyz"));
        } finally {
            server.stop(0);
        }
    }
}
