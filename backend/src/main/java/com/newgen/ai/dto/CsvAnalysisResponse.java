package com.newgen.ai.dto;

import java.util.List;
import java.util.Map;

public record CsvAnalysisResponse(
        String status,
        Long datasetId,
        String fileName,
        int rowCount,
        int columnCount,
        int duplicateRowsRemoved,
        int totalMissingCells,
        List<String> columns,
        List<ColumnStatDto> columnStats,
        List<KpiDto> kpis,
        List<Map<String, String>> rawPreview,
        List<Map<String, String>> cleanedPreview,
        String statsSummary,
        String aiInsights,
        String aiStatus,
        String provider,
        String model
) {
    public record ColumnStatDto(
            String name,
            String type,
            int nonNullCount,
            int missingCount,
            double missingPercent,
            int uniqueCount,
            Double min,
            Double max,
            Double mean,
            Double median,
            Double stdDev,
            String topValues
    ) {}

    public record KpiDto(
            String label,
            String value,
            String detail
    ) {}
}
