package com.newgen.ai.llm;

import com.newgen.ai.entity.ChatMessage;

import java.util.List;
import java.util.function.Consumer;

public interface LlmProviderClient {

    String getProviderKey();

    String getDisplayName();

    String getDefaultModel();

    boolean isConfigured();

    String getConfigurationHint();

    List<String> getSupportedModels();

    String generateReply(List<ChatMessage> history, String prompt, String systemInstruction, String model);

    default void streamReply(
            List<ChatMessage> history,
            String prompt,
            String systemInstruction,
            String model,
            Consumer<String> onChunk
    ) {
        String full = generateReply(history, prompt, systemInstruction, model);
        onChunk.accept(full);
    }
}
