package com.newgen.ai.controller;

import com.newgen.ai.dto.*;
import com.newgen.ai.llm.LlmRouterService;
import com.newgen.ai.model.ChatRequest;
import com.newgen.ai.model.ChatResponse;
import com.newgen.ai.service.ChatService;
import com.newgen.ai.service.CsvAnalysisService;
import com.newgen.ai.service.PromptIntelligenceService;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class AssistantController {

    private final ChatService chatService;
    private final CsvAnalysisService csvAnalysisService;
    private final LlmRouterService llmRouterService;
    private final PromptIntelligenceService promptIntelligenceService;
    private final JdbcTemplate jdbcTemplate;

    public AssistantController(
            ChatService chatService,
            CsvAnalysisService csvAnalysisService,
            LlmRouterService llmRouterService,
            PromptIntelligenceService promptIntelligenceService,
            JdbcTemplate jdbcTemplate
    ) {
        this.chatService = chatService;
        this.csvAnalysisService = csvAnalysisService;
        this.llmRouterService = llmRouterService;
        this.promptIntelligenceService = promptIntelligenceService;
        this.jdbcTemplate = jdbcTemplate;
    }

    @GetMapping("/health")
    public Map<String, Object> health() {
        boolean dbConnected = false;
        String dbVersion = "unavailable";
        try {
            dbVersion = jdbcTemplate.queryForObject("SELECT VERSION()", String.class);
            dbConnected = true;
        } catch (Exception mysqlEx) {
            try {
                jdbcTemplate.queryForObject("SELECT 1", Integer.class);
                dbConnected = true;
                dbVersion = "H2 (embedded)";
            } catch (Exception ignored) {
            }
        }

        ModelsResponse models = llmRouterService.getModelsOverview();
        long configuredProviders = models.providers().stream().filter(ModelsResponse.ProviderStatusDto::configured).count();

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("status", dbConnected ? "ok" : "degraded");
        res.put("service", "New Generation AI backend");
        res.put("databaseConnected", dbConnected);
        res.put("databaseVersion", dbVersion);
        res.put("configuredProviders", configuredProviders);
        res.put("defaultProvider", models.defaultProvider());
        res.put("defaultModel", models.defaultModel());
        return res;
    }

    @PostMapping("/assistant/process")
    public ChatResponse process(@Valid @RequestBody ChatRequest request) {
        return chatService.chat(request);
    }

    @PostMapping("/assistant/chat")
    public ChatResponse chat(@Valid @RequestBody ChatRequest request) {
        return chatService.chat(request);
    }

    @PostMapping(value = "/assistant/chat/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamChat(@Valid @RequestBody ChatRequest request) {
        return chatService.streamChat(request);
    }

    @GetMapping("/assistant/history")
    public List<ConversationHistoryDto> listHistory() {
        return chatService.listConversations();
    }

    @GetMapping("/assistant/history/{sessionId}")
    public ConversationHistoryDto getConversation(@PathVariable String sessionId) {
        return chatService.getConversation(sessionId);
    }

    @DeleteMapping("/assistant/history/{sessionId}")
    public Map<String, String> deleteConversation(@PathVariable String sessionId) {
        chatService.deleteConversation(sessionId);
        return Map.of("status", "deleted", "sessionId", sessionId);
    }

    @GetMapping("/assistant/models")
    public ModelsResponse models() {
        return llmRouterService.getModelsOverview();
    }

    @PostMapping("/assistant/models/test")
    public ModelTestResponse testModel(@RequestBody(required = false) ModelTestRequest request) {
        String provider = request != null ? request.provider() : null;
        String model = request != null ? request.model() : null;
        return llmRouterService.testConnection(provider, model);
    }

    @PostMapping("/assistant/compare")
    public CompareResponse compareModels(@Valid @RequestBody CompareRequest request) {
        PreferenceDto prefs = chatService.getPreferences();
        String sys = promptIntelligenceService.buildSystemInstruction(
                request.prompt(),
                request.language(),
                prefs.responseLanguage(),
                prefs.systemStyle(),
                null
        );
        return llmRouterService.compareModels(request, sys);
    }

    @GetMapping("/assistant/preferences")
    public PreferenceDto getPreferences() {
        return chatService.getPreferences();
    }

    @PutMapping("/assistant/preferences")
    public PreferenceDto updatePreferences(@Valid @RequestBody PreferenceDto dto) {
        return chatService.updatePreferences(dto);
    }

    @PostMapping(value = "/assistant/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public CsvAnalysisResponse uploadCsv(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "sessionId", required = false) String sessionId,
            @RequestParam(value = "provider", required = false) String provider,
            @RequestParam(value = "model", required = false) String model,
            @RequestParam(value = "includeAiInsights", defaultValue = "false") boolean includeAiInsights
    ) {
        return csvAnalysisService.uploadAndProfile(file, sessionId, provider, model, includeAiInsights);
    }

    @PostMapping("/assistant/analyze")
    public Map<String, Object> analyze(@Valid @RequestBody AnalyzeRequest request) {
        return csvAnalysisService.analyzeWithAi(request);
    }
}
