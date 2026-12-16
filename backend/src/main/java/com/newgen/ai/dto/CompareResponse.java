package com.newgen.ai.dto;

import java.util.List;

public record CompareResponse(
        String status,
        String prompt,
        List<ModelComparisonItem> results
) {
    public record ModelComparisonItem(
            String provider,
            String displayName,
            String model,
            String status,
            boolean configured,
            long latencyMs,
            String answer,
            String errorMessage
    ) {}
}
