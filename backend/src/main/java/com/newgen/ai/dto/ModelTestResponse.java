package com.newgen.ai.dto;

public record ModelTestResponse(
        String status,
        String provider,
        String model,
        boolean configured,
        boolean connected,
        long latencyMs,
        String message,
        String sampleReply
) {}
