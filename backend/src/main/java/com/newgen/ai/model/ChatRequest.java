package com.newgen.ai.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ChatRequest(
        @NotBlank(message = "Session ID is required") @Size(max = 100) String sessionId,
        @NotBlank(message = "Prompt cannot be empty") @Size(max = 20000) String prompt,
        @Size(max = 40) String provider,
        @Size(max = 100) String model,
        @Size(max = 40) String language,
        @Size(max = 4000) String systemPrompt
) {
    public ChatRequest(String sessionId, String prompt) {
        this(sessionId, prompt, null, null, null, null);
    }
}
