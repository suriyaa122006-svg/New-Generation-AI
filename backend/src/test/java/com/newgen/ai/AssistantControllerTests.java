package com.newgen.ai;

import com.newgen.ai.service.ChatService;
import com.newgen.ai.service.PromptIntelligenceService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class AssistantControllerTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ChatService chatService;

    @Test
    void healthEndpointReportsDatabaseAndService() throws Exception {
        mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ok"))
                .andExpect(jsonPath("$.databaseConnected").value(true));
    }

    @Test
    void modelsEndpointListsProvidersAndUnconfiguredStatus() throws Exception {
        mockMvc.perform(get("/api/assistant/models"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.defaultProvider").value("gemini"))
                .andExpect(jsonPath("$.providers[0].provider").value("gemini"))
                .andExpect(jsonPath("$.providers[0].configured").value(false));
    }

    @Test
    void chatReturns503WhenApiKeyMissingInsteadOfFakingAnswer() throws Exception {
        mockMvc.perform(post("/api/assistant/chat")
                        .contentType(Objects.requireNonNull(MediaType.APPLICATION_JSON))
                        .content("{\"sessionId\":\"test-s1\",\"prompt\":\"Hello\"}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error").value("LLM_NOT_CONFIGURED"));
    }

    @Test
    void historyPersistsAndRetrievesConversations() throws Exception {
        chatService.persistExchange("hist-1", "What is Java?", "Java is a programming language.", "gemini", "gemini-2.0-flash");

        mockMvc.perform(get("/api/assistant/history"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].sessionId").value("hist-1"));

        mockMvc.perform(get("/api/assistant/history/hist-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.messages.length()").value(2))
                .andExpect(jsonPath("$.messages[0].content").value("What is Java?"));
    }

    @Test
    void csvUploadCleansDuplicatesAndComputesKpis() throws Exception {
        String csv = "product,sales,region\nLaptop,1200,South\nLaptop,1200,South\nPhone,800,\n";
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "sales.csv",
                "text/csv",
                csv.getBytes(StandardCharsets.UTF_8)
        );

        mockMvc.perform(multipart("/api/assistant/upload")
                        .file(file)
                        .param("includeAiInsights", "false"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("success"))
                .andExpect(jsonPath("$.rowCount").value(2))
                .andExpect(jsonPath("$.duplicateRowsRemoved").value(1))
                .andExpect(jsonPath("$.totalMissingCells").value(1))
                .andExpect(jsonPath("$.columnStats[1].mean").value(1000.0));
    }

    @Test
    void dotEnvLoaderReadsNonEmptyPropertiesWithoutOverwriting() throws Exception {
        Path tempEnv = Files.createTempFile("newgen-test", ".env");
        try {
            Files.writeString(tempEnv, "NEWGEN_TEST_KEY=\"test-value-123\"\n# comment\nEMPTY_KEY=\n");
            System.clearProperty("NEWGEN_TEST_KEY");
            System.clearProperty("EMPTY_KEY");
            NewGenerationAiApplication.loadDotEnvFile(tempEnv);
            org.junit.jupiter.api.Assertions.assertEquals("test-value-123", System.getProperty("NEWGEN_TEST_KEY"));
            org.junit.jupiter.api.Assertions.assertNull(System.getProperty("EMPTY_KEY"));
        } finally {
            System.clearProperty("NEWGEN_TEST_KEY");
            Files.deleteIfExists(tempEnv);
        }
    }

    @Test
    void processEndpointValidatesEmptyPromptAndAllowsCorsPreflight() throws Exception {
        mockMvc.perform(post("/api/assistant/process")
                        .contentType(Objects.requireNonNull(MediaType.APPLICATION_JSON))
                        .content("{\"sessionId\":\"\",\"prompt\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"));

        mockMvc.perform(options("/api/assistant/process")
                        .header("Origin", "http://localhost:5174")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5174"));

        mockMvc.perform(options("/api/assistant/process")
                        .header("Origin", "http://localhost:5175")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5175"));
    }

    @Test
    void modelTestAndPreferencesEndpointsWorkWithoutExposingSecrets() throws Exception {
        mockMvc.perform(post("/api/assistant/models/test")
                        .contentType(Objects.requireNonNull(MediaType.APPLICATION_JSON))
                        .content("{\"provider\":\"gemini\",\"model\":\"gemini-3.5-flash-lite\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("unconfigured"))
                .andExpect(jsonPath("$.configured").value(false))
                .andExpect(jsonPath("$.connected").value(false));

        mockMvc.perform(put("/api/assistant/preferences")
                        .contentType(Objects.requireNonNull(MediaType.APPLICATION_JSON))
                        .content("{\"defaultProvider\":\"gemini\",\"defaultModel\":\"gemini-3.5-flash-lite\",\"responseLanguage\":\"Tamil\",\"systemStyle\":\"beginner\",\"voiceEnabled\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.responseLanguage").value("Tamil"));
    }

    @Test
    void promptIntelligenceRespectsGlobalLanguageAndExplicitOverrides() {
        PromptIntelligenceService svc = new PromptIntelligenceService();
        org.junit.jupiter.api.Assertions.assertEquals("TAMIL",
                svc.resolveTargetLanguage("Explain Java OOP concepts.", "Tamil", "English"));
        org.junit.jupiter.api.Assertions.assertEquals("ENGLISH",
                svc.resolveTargetLanguage("Artificial Intelligence என்றால் என்ன?", "English", "Tamil"));
        org.junit.jupiter.api.Assertions.assertEquals("ENGLISH",
                svc.resolveTargetLanguage("Answer in English: Python na enna?", "Tamil", "Tamil"));
        org.junit.jupiter.api.Assertions.assertEquals("TAMIL",
                svc.resolveTargetLanguage("தமிழில் விளக்கவும்: What is SQL?", "English", "English"));
    }

    @Test
    void compareEndpointReturnsUnconfiguredStatusWithoutFakingReplies() throws Exception {
        mockMvc.perform(post("/api/assistant/compare")
                        .contentType(Objects.requireNonNull(MediaType.APPLICATION_JSON))
                        .content("{\"prompt\":\"Hello\",\"language\":\"English\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("success"))
                .andExpect(jsonPath("$.results[0].configured").value(false))
                .andExpect(jsonPath("$.results[0].status").value("unconfigured"));
    }
}
