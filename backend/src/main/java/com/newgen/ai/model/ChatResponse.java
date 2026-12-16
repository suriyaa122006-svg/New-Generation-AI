package com.newgen.ai.model;

import java.time.Instant;

public record ChatResponse(
        String status,
        String sessionId,
        String answer,
        String provider,
        String model,
        Instant timestamp
) {
    public ChatResponse(String status, String answer, String model) {
        this(status, null, answer, "gemini", model, Instant.now());
    }
}
