package com.newgen.ai.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.newgen.ai.dto.AnalyzeRequest;
import com.newgen.ai.dto.CsvAnalysisResponse;
import com.newgen.ai.entity.UploadedDataset;
import com.newgen.ai.llm.LlmProviderClient;
import com.newgen.ai.llm.LlmProviderException;
import com.newgen.ai.llm.LlmRouterService;
import com.newgen.ai.repository.UploadedDatasetRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;

@Service
public class CsvAnalysisService {

    private static final int MAX_ROWS = 50_000;
    private static final int PREVIEW_LIMIT = 8;

    private final UploadedDatasetRepository datasetRepository;
    private final LlmRouterService llmRouterService;
    private final ObjectMapper mapper;

    public CsvAnalysisService(
            UploadedDatasetRepository datasetRepository,
            LlmRouterService llmRouterService,
            ObjectMapper mapper
    ) {
        this.datasetRepository = datasetRepository;
        this.llmRouterService = llmRouterService;
        this.mapper = mapper;
    }

    @Transactional
    public CsvAnalysisResponse uploadAndProfile(
            MultipartFile file,
            String sessionId,
            String provider,
            String model,
            boolean includeAiInsights
    ) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Please select a non-empty CSV file.");
        }
        String fileName = Optional.ofNullable(file.getOriginalFilename()).orElse("dataset.csv");
        if (!fileName.toLowerCase(Locale.ROOT).endsWith(".csv")) {
            throw new IllegalArgumentException("Only .csv files are supported in Data Analyst mode.");
        }

        List<List<String>> parsedRows = parseCsv(file);
        if (parsedRows.size() < 2) {
            throw new IllegalArgumentException("CSV file must include a header row and at least one data row.");
        }

        List<String> rawHeaders = parsedRows.get(0);
        List<String> headers = normalizeHeaders(rawHeaders);
        int colCount = headers.size();

        List<Map<String, String>> rawPreview = new ArrayList<>();
        List<Map<String, String>> cleanedRows = new ArrayList<>();
        Set<String> seenRowKeys = new HashSet<>();
        int duplicateRowsRemoved = 0;

        for (int i = 1; i < parsedRows.size(); i++) {
            List<String> rowValues = parsedRows.get(i);
            if (isEntireRowEmpty(rowValues)) continue;

            Map<String, String> rawMap = new LinkedHashMap<>();
            Map<String, String> cleanMap = new LinkedHashMap<>();
            StringBuilder dedupKey = new StringBuilder();

            for (int c = 0; c < colCount; c++) {
                String col = headers.get(c);
                String rawVal = c < rowValues.size() ? rowValues.get(c) : "";
                String cleanVal = normalizeCell(rawVal);
                rawMap.put(col, rawVal);
                cleanMap.put(col, cleanVal);
                dedupKey.append(cleanVal).append('\u0001');
            }

            if (rawPreview.size() < PREVIEW_LIMIT) {
                rawPreview.add(rawMap);
            }

            if (seenRowKeys.add(dedupKey.toString())) {
                cleanedRows.add(cleanMap);
            } else {
                duplicateRowsRemoved++;
            }
        }

        if (cleanedRows.isEmpty()) {
            throw new IllegalArgumentException("CSV file contains no valid data rows.");
        }

        List<CsvAnalysisResponse.ColumnStatDto> columnStats = computeColumnStats(headers, cleanedRows);
        int totalMissingCells = columnStats.stream().mapToInt(CsvAnalysisResponse.ColumnStatDto::missingCount).sum();
        List<CsvAnalysisResponse.KpiDto> kpis = computeKpis(cleanedRows.size(), colCount, totalMissingCells, duplicateRowsRemoved, columnStats);
        List<Map<String, String>> cleanedPreview = cleanedRows.subList(0, Math.min(PREVIEW_LIMIT, cleanedRows.size()));
        String statsSummary = buildStatsSummary(fileName, cleanedRows.size(), colCount, totalMissingCells, duplicateRowsRemoved, columnStats, kpis);

        UploadedDataset dataset = new UploadedDataset();
        dataset.setSessionId(sessionId);
        dataset.setFileName(fileName);
        dataset.setRowCount(cleanedRows.size());
        dataset.setColumnCount(colCount);
        dataset.setColumnsJson(toJson(headers));
        dataset.setSummaryText(statsSummary);
        dataset = datasetRepository.save(dataset);

        String aiInsights = null;
        String aiStatus = "skipped";
        String usedProvider = provider;
        String usedModel = model;

        if (includeAiInsights) {
            LlmProviderClient client = llmRouterService.resolveClient(provider);
            usedProvider = client.getProviderKey();
            usedModel = llmRouterService.resolveModel(client, model);
            if (!client.isConfigured()) {
                aiStatus = "unconfigured";
                aiInsights = client.getConfigurationHint();
            } else {
                try {
                    aiInsights = generateDatasetInsights(client, usedModel, statsSummary, cleanedPreview, null, null);
                    aiStatus = "success";
                } catch (LlmProviderException ex) {
                    aiStatus = "error";
                    aiInsights = ex.getMessage();
                }
            }
        }

        return new CsvAnalysisResponse(
                "success",
                dataset.getId(),
                fileName,
                cleanedRows.size(),
                colCount,
                duplicateRowsRemoved,
                totalMissingCells,
                headers,
                columnStats,
                kpis,
                rawPreview,
                cleanedPreview,
                statsSummary,
                aiInsights,
                aiStatus,
                usedProvider,
                usedModel
        );
    }

    public Map<String, Object> analyzeWithAi(AnalyzeRequest request) {
        LlmProviderClient client = llmRouterService.resolveClient(request.provider());
        String usedModel = llmRouterService.resolveModel(client, request.model());
        String insights = generateDatasetInsights(
                client,
                usedModel,
                request.statsSummary(),
                request.sampleRows(),
                request.question(),
                request.language()
        );
        return Map.of(
                "status", "success",
                "fileName", request.fileName(),
                "provider", client.getProviderKey(),
                "model", usedModel,
                "insights", insights
        );
    }

    private String generateDatasetInsights(
            LlmProviderClient client,
            String model,
            String statsSummary,
            List<Map<String, String>> sampleRows,
            String userQuestion,
            String language
    ) {
        StringBuilder prompt = new StringBuilder();
        prompt.append("Analyze the uploaded CSV dataset strictly using the verified statistics and sample rows below. ")
              .append("Do not invent numbers or columns that are not present.\n\n")
              .append("=== VERIFIED DATASET PROFILE ===\n")
              .append(statsSummary)
              .append("\n=== SAMPLE ROWS (CLEANED) ===\n")
              .append(toJson(sampleRows == null ? List.of() : sampleRows))
              .append("\n\n");

        if (userQuestion != null && !userQuestion.isBlank()) {
            prompt.append("User Question: ").append(userQuestion.trim()).append("\n");
        } else {
            prompt.append("Provide:\n")
                  .append("1. Key findings & trends supported by the statistics\n")
                  .append("2. Data quality & missing-value observations\n")
                  .append("3. Recommended KPIs and next analyses\n");
        }

        String sys = "You are a senior Data Analyst AI. Base every number on the provided dataset summary. "
                + ("Tamil".equalsIgnoreCase(language)
                    ? "Respond in clear Tamil with accurate metric names."
                    : "Respond in clear, structured Markdown.");

        return client.generateReply(List.of(), prompt.toString(), sys, model);
    }

    private List<List<String>> parseCsv(MultipartFile file) {
        List<List<String>> rows = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8))) {
            StringBuilder currentRecord = new StringBuilder();
            boolean inQuotes = false;
            String line;
            boolean firstLine = true;

            while ((line = reader.readLine()) != null) {
                if (firstLine) {
                    firstLine = false;
                    if (line.startsWith("\uFEFF")) {
                        line = line.substring(1);
                    }
                }
                if (!currentRecord.isEmpty()) {
                    currentRecord.append('\n');
                }
                currentRecord.append(line);
                inQuotes = updateQuoteState(inQuotes, line);

                if (!inQuotes) {
                    rows.add(splitCsvLine(currentRecord.toString()));
                    currentRecord.setLength(0);
                    if (rows.size() > MAX_ROWS + 1) {
                        throw new IllegalArgumentException("CSV exceeds maximum supported limit of " + MAX_ROWS + " rows.");
                    }
                }
            }
            if (!currentRecord.isEmpty()) {
                rows.add(splitCsvLine(currentRecord.toString()));
            }
        } catch (IOException ex) {
            throw new IllegalArgumentException("Failed to read CSV file: " + ex.getMessage(), ex);
        }
        return rows;
    }

    private boolean updateQuoteState(boolean initialInQuotes, String line) {
        boolean inQuotes = initialInQuotes;
        for (int i = 0; i < line.length(); i++) {
            if (line.charAt(i) == '"') {
                if (inQuotes && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    i++;
                } else {
                    inQuotes = !inQuotes;
                }
            }
        }
        return inQuotes;
    }

    private List<String> splitCsvLine(String record) {
        List<String> cells = new ArrayList<>();
        StringBuilder sb = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < record.length(); i++) {
            char ch = record.charAt(i);
            if (ch == '"') {
                if (inQuotes && i + 1 < record.length() && record.charAt(i + 1) == '"') {
                    sb.append('"');
                    i++;
                } else {
                    inQuotes = !inQuotes;
                }
            } else if (ch == ',' && !inQuotes) {
                cells.add(sb.toString());
                sb.setLength(0);
            } else {
                sb.append(ch);
            }
        }
        cells.add(sb.toString());
        return cells;
    }

    private List<String> normalizeHeaders(List<String> rawHeaders) {
        List<String> headers = new ArrayList<>();
        Set<String> used = new HashSet<>();
        for (int i = 0; i < rawHeaders.size(); i++) {
            String base = rawHeaders.get(i) == null ? "" : rawHeaders.get(i).trim();
            if (base.isEmpty()) {
                base = "column_" + (i + 1);
            }
            String candidate = base;
            int suffix = 2;
            while (!used.add(candidate)) {
                candidate = base + "_" + suffix++;
            }
            headers.add(candidate);
        }
        return headers;
    }

    private boolean isEntireRowEmpty(List<String> values) {
        for (String v : values) {
            if (v != null && !v.trim().isEmpty()) return false;
        }
        return true;
    }

    private String normalizeCell(String raw) {
        if (raw == null) return "";
        String trimmed = raw.trim();
        if (trimmed.equalsIgnoreCase("null") || trimmed.equalsIgnoreCase("na") || trimmed.equalsIgnoreCase("n/a")) {
            return "";
        }
        return trimmed;
    }

    private List<CsvAnalysisResponse.ColumnStatDto> computeColumnStats(
            List<String> headers,
            List<Map<String, String>> rows
    ) {
        List<CsvAnalysisResponse.ColumnStatDto> stats = new ArrayList<>();
        int totalRows = rows.size();

        for (String col : headers) {
            int missing = 0;
            List<Double> numericValues = new ArrayList<>();
            Map<String, Integer> freq = new LinkedHashMap<>();
            boolean allNonEmptyNumeric = true;

            for (Map<String, String> row : rows) {
                String val = row.getOrDefault(col, "");
                if (val.isEmpty()) {
                    missing++;
                    continue;
                }
                freq.put(val, freq.getOrDefault(val, 0) + 1);
                try {
                    String numCandidate = val.replace(",", "");
                    double parsed = Double.parseDouble(numCandidate);
                    if (Double.isFinite(parsed)) {
                        numericValues.add(parsed);
                    } else {
                        allNonEmptyNumeric = false;
                    }
                } catch (NumberFormatException ex) {
                    allNonEmptyNumeric = false;
                }
            }

            int nonNull = totalRows - missing;
            double missingPct = totalRows == 0 ? 0.0 : round2((missing * 100.0) / totalRows);
            boolean isNumeric = nonNull > 0 && allNonEmptyNumeric;

            Double min = null, max = null, mean = null, median = null, stdDev = null;
            if (isNumeric) {
                Collections.sort(numericValues);
                min = round2(numericValues.get(0));
                max = round2(numericValues.get(numericValues.size() - 1));
                double sum = 0.0;
                for (double v : numericValues) sum += v;
                double avg = sum / numericValues.size();
                mean = round2(avg);

                int n = numericValues.size();
                double med = (n % 2 == 1)
                        ? numericValues.get(n / 2)
                        : (numericValues.get(n / 2 - 1) + numericValues.get(n / 2)) / 2.0;
                median = round2(med);

                double sq = 0.0;
                for (double v : numericValues) sq += Math.pow(v - avg, 2);
                stdDev = round2(Math.sqrt(sq / n));
            }

            String topValues = freq.entrySet().stream()
                    .sorted((a, b) -> Integer.compare(b.getValue(), a.getValue()))
                    .limit(3)
                    .map(e -> e.getKey() + " (" + e.getValue() + ")")
                    .reduce((a, b) -> a + ", " + b)
                    .orElse("—");

            stats.add(new CsvAnalysisResponse.ColumnStatDto(
                    col,
                    isNumeric ? "numeric" : "text",
                    nonNull,
                    missing,
                    missingPct,
                    freq.size(),
                    min,
                    max,
                    mean,
                    median,
                    stdDev,
                    topValues
            ));
        }
        return stats;
    }

    private List<CsvAnalysisResponse.KpiDto> computeKpis(
            int rows,
            int cols,
            int missingCells,
            int duplicatesRemoved,
            List<CsvAnalysisResponse.ColumnStatDto> stats
    ) {
        List<CsvAnalysisResponse.KpiDto> kpis = new ArrayList<>();
        int totalCells = Math.max(1, rows * cols);
        double completeness = round2(((totalCells - missingCells) * 100.0) / totalCells);
        long numericCount = stats.stream().filter(s -> "numeric".equals(s.type())).count();

        kpis.add(new CsvAnalysisResponse.KpiDto("Clean Rows", String.valueOf(rows), duplicatesRemoved + " duplicate(s) removed"));
        kpis.add(new CsvAnalysisResponse.KpiDto("Columns", String.valueOf(cols), numericCount + " numeric, " + (cols - numericCount) + " text"));
        kpis.add(new CsvAnalysisResponse.KpiDto("Data Completeness", completeness + "%", missingCells + " missing cell(s)"));

        stats.stream()
                .filter(s -> "numeric".equals(s.type()) && s.mean() != null)
                .limit(2)
                .forEach(s -> kpis.add(new CsvAnalysisResponse.KpiDto(
                        "Avg " + s.name(),
                        String.valueOf(s.mean()),
                        "Range: " + s.min() + " to " + s.max()
                )));
        return kpis;
    }

    private String buildStatsSummary(
            String fileName,
            int rows,
            int cols,
            int missingCells,
            int duplicatesRemoved,
            List<CsvAnalysisResponse.ColumnStatDto> stats,
            List<CsvAnalysisResponse.KpiDto> kpis
    ) {
        StringBuilder sb = new StringBuilder();
        sb.append("File: ").append(fileName)
          .append(" | Clean Rows: ").append(rows)
          .append(" | Columns: ").append(cols)
          .append(" | Duplicates Removed: ").append(duplicatesRemoved)
          .append(" | Missing Cells: ").append(missingCells).append("\n");
        sb.append("KPIs:\n");
        for (CsvAnalysisResponse.KpiDto kpi : kpis) {
            sb.append("- ").append(kpi.label()).append(": ").append(kpi.value())
              .append(" (").append(kpi.detail()).append(")\n");
        }
        sb.append("Columns:\n");
        for (CsvAnalysisResponse.ColumnStatDto s : stats) {
            sb.append("- ").append(s.name()).append(" [").append(s.type()).append("]: ")
              .append("nonNull=").append(s.nonNullCount())
              .append(", missing=").append(s.missingCount()).append(" (").append(s.missingPercent()).append("%)")
              .append(", unique=").append(s.uniqueCount());
            if ("numeric".equals(s.type())) {
                sb.append(", min=").append(s.min())
                  .append(", max=").append(s.max())
                  .append(", mean=").append(s.mean())
                  .append(", median=").append(s.median())
                  .append(", stdDev=").append(s.stdDev());
            } else {
                sb.append(", top=").append(s.topValues());
            }
            sb.append("\n");
        }
        return sb.toString();
    }

    private double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    private String toJson(Object value) {
        try {
            return mapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            return "[]";
        }
    }
}
