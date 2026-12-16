package com.newgen.ai.dto;

import java.time.Instant;
import java.util.List;

public record ConversationHistoryDto(
        String sessionId,
        String title,
        String provider,
        String model,
        long messageCount,
        Instant updatedAt,
        List<MessageItemDto> messages
) {
    public record MessageItemDto(
            Long id,
            String role,
            String content,
            String provider,
            String model,
            Instant createdAt
    ) {}
}
