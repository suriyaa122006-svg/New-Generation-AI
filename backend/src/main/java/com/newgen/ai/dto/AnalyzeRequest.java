package com.newgen.ai.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;

public record AnalyzeRequest(
        @Size(max = 100) String sessionId,
        Long datasetId,
        @NotBlank @Size(max = 255) String fileName,
        int rowCount,
        List<String> columns,
        @NotBlank @Size(max = 20000) String statsSummary,
        List<Map<String, String>> sampleRows,
        @Size(max = 4000) String question,
        @Size(max = 40) String provider,
        @Size(max = 100) String model,
        @Size(max = 40) String language
) {}
