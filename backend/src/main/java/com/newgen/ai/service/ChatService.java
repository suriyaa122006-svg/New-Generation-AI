package com.newgen.ai.service;

import com.newgen.ai.config.LlmProperties;
import com.newgen.ai.dto.ConversationHistoryDto;
import com.newgen.ai.dto.PreferenceDto;
import com.newgen.ai.entity.AssistantPreference;
import com.newgen.ai.entity.ChatConversation;
import com.newgen.ai.entity.ChatMessage;
import com.newgen.ai.entity.ModelConfiguration;
import com.newgen.ai.entity.UserEntity;
import com.newgen.ai.llm.LlmProviderClient;
import com.newgen.ai.llm.LlmProviderException;
import com.newgen.ai.llm.LlmRouterService;
import com.newgen.ai.model.ChatRequest;
import com.newgen.ai.model.ChatResponse;
import com.newgen.ai.repository.AssistantPreferenceRepository;
import com.newgen.ai.repository.ChatConversationRepository;
import com.newgen.ai.repository.ChatMessageRepository;
import com.newgen.ai.repository.ModelConfigurationRepository;
import com.newgen.ai.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;

@Service
public class ChatService {

    private final ChatConversationRepository conversationRepository;
    private final ChatMessageRepository messageRepository;
    private final AssistantPreferenceRepository preferenceRepository;
    private final ModelConfigurationRepository modelConfigurationRepository;
    private final UserRepository userRepository;
    private final LlmRouterService llmRouterService;
    private final LlmProperties llmProperties;
    private final TransactionTemplate transactionTemplate;
    private final PromptIntelligenceService promptIntelligence;

    public ChatService(
            ChatConversationRepository conversationRepository,
            ChatMessageRepository messageRepository,
            AssistantPreferenceRepository preferenceRepository,
            ModelConfigurationRepository modelConfigurationRepository,
            UserRepository userRepository,
            LlmRouterService llmRouterService,
            LlmProperties llmProperties,
            TransactionTemplate transactionTemplate,
            PromptIntelligenceService promptIntelligence
    ) {
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.preferenceRepository = preferenceRepository;
        this.modelConfigurationRepository = modelConfigurationRepository;
        this.userRepository = userRepository;
        this.llmRouterService = llmRouterService;
        this.llmProperties = llmProperties;
        this.transactionTemplate = transactionTemplate;
        this.promptIntelligence = promptIntelligence;
    }

    @Transactional
    public ChatResponse chat(ChatRequest request) {
        String sessionId = request.sessionId().trim();
        String prompt = request.prompt().trim();

        LlmProviderClient client = llmRouterService.resolveClient(request.provider());
        String model = llmRouterService.resolveModel(client, request.model());
        String systemInstruction = buildSystemInstruction(prompt, request.language(), request.systemPrompt());

        List<ChatMessage> history = loadRecentHistory(sessionId);
        String answer = client.generateReply(history, prompt, systemInstruction, model);

        persistExchange(sessionId, prompt, answer, client.getProviderKey(), model);
        return new ChatResponse("success", sessionId, answer, client.getProviderKey(), model, Instant.now());
    }

    public SseEmitter streamChat(ChatRequest request) {
        String sessionId = request.sessionId().trim();
        String prompt = request.prompt().trim();

        LlmProviderClient client = llmRouterService.resolveClient(request.provider());
        if (!client.isConfigured()) {
            throw new LlmProviderException(client.getConfigurationHint(), 503, true);
        }
        String model = llmRouterService.resolveModel(client, request.model());
        String systemInstruction = buildSystemInstruction(prompt, request.language(), request.systemPrompt());
        List<ChatMessage> history = loadRecentHistory(sessionId);

        SseEmitter emitter = new SseEmitter(150_000L);
        emitter.onTimeout(emitter::complete);
        CompletableFuture.runAsync(() -> {
            StringBuilder fullAnswer = new StringBuilder();
            try {
                client.streamReply(history, prompt, systemInstruction, model, chunk -> {
                    fullAnswer.append(chunk);
                    try {
                        emitter.send(SseEmitter.event().name("chunk").data(Objects.requireNonNull(Map.of("text", chunk))));
                    } catch (IOException ioEx) {
                        throw new RuntimeException(ioEx);
                    }
                });

                String answer = fullAnswer.toString();
                transactionTemplate.executeWithoutResult(status ->
                        persistExchange(sessionId, prompt, answer, client.getProviderKey(), model));
                emitter.send(SseEmitter.event().name("done").data(Objects.requireNonNull(Map.of(
                        "status", "success",
                        "sessionId", sessionId,
                        "provider", client.getProviderKey(),
                        "model", model,
                        "answer", answer
                ))));
                emitter.complete();
            } catch (Exception ex) {
                try {
                    emitter.send(SseEmitter.event().name("error").data(Objects.requireNonNull(Map.of(
                            "status", "error",
                            "message", ex.getMessage() != null ? ex.getMessage() : "Google Gemini is temporarily unavailable."
                    ))));
                    emitter.complete();
                } catch (IOException sendEx) {
                    emitter.completeWithError(ex);
                }
            }
        });
        return emitter;
    }

    @Transactional
    public void persistExchange(String sessionId, String prompt, String answer, String provider, String model) {
        UserEntity defaultUser = userRepository.findByUsername("local-user").orElse(null);
        ChatConversation conversation = conversationRepository.findBySessionId(sessionId)
                .orElseGet(() -> {
                    ChatConversation c = new ChatConversation();
                    c.setSessionId(sessionId);
                    c.setUser(defaultUser);
                    c.setTitle(deriveTitle(prompt));
                    c.setProvider(provider);
                    c.setModel(model);
                    return conversationRepository.save(c);
                });

        conversation.setProvider(provider);
        conversation.setModel(model);
        if (conversation.getTitle() == null || conversation.getTitle().isBlank() || "New Conversation".equals(conversation.getTitle())) {
            conversation.setTitle(deriveTitle(prompt));
        }
        conversation.setUpdatedAt(Instant.now());
        conversation = conversationRepository.save(conversation);

        ChatMessage userMsg = new ChatMessage();
        userMsg.setConversation(conversation);
        userMsg.setSessionId(sessionId);
        userMsg.setRole("user");
        userMsg.setContent(prompt);
        userMsg.setProvider(provider);
        userMsg.setModel(model);
        messageRepository.save(userMsg);

        ChatMessage assistantMsg = new ChatMessage();
        assistantMsg.setConversation(conversation);
        assistantMsg.setSessionId(sessionId);
        assistantMsg.setRole("assistant");
        assistantMsg.setContent(answer);
        assistantMsg.setProvider(provider);
        assistantMsg.setModel(model);
        messageRepository.save(assistantMsg);
    }

    @Transactional(readOnly = true)
    public List<ConversationHistoryDto> listConversations() {
        return conversationRepository.findAllByOrderByUpdatedAtDesc().stream()
                .map(c -> new ConversationHistoryDto(
                        c.getSessionId(),
                        c.getTitle(),
                        c.getProvider(),
                        c.getModel(),
                        messageRepository.countBySessionId(c.getSessionId()),
                        c.getUpdatedAt(),
                        List.of()
                ))
                .toList();
    }

    @Transactional(readOnly = true)
    public ConversationHistoryDto getConversation(String sessionId) {
        ChatConversation c = conversationRepository.findBySessionId(sessionId)
                .orElseThrow(() -> new IllegalArgumentException("Conversation not found: " + sessionId));
        List<ConversationHistoryDto.MessageItemDto> items = messageRepository
                .findBySessionIdOrderByCreatedAtAscIdAsc(sessionId)
                .stream()
                .map(m -> new ConversationHistoryDto.MessageItemDto(
                        m.getId(),
                        m.getRole(),
                        m.getContent(),
                        m.getProvider(),
                        m.getModel(),
                        m.getCreatedAt()
                ))
                .toList();
        return new ConversationHistoryDto(
                c.getSessionId(),
                c.getTitle(),
                c.getProvider(),
                c.getModel(),
                items.size(),
                c.getUpdatedAt(),
                items
        );
    }

    @Transactional
    public void deleteConversation(String sessionId) {
        conversationRepository.deleteBySessionId(sessionId);
    }

    @Transactional(readOnly = true)
    public PreferenceDto getPreferences() {
        return preferenceRepository.findTopByOrderByIdAsc()
                .map(p -> new PreferenceDto(
                        p.getDefaultProvider(),
                        p.getDefaultModel(),
                        p.getResponseLanguage(),
                        p.getSystemStyle(),
                        p.isVoiceEnabled()
                ))
                .orElse(new PreferenceDto("gemini", "gemini-2.0-flash", "English", "balanced", true));
    }

    @Transactional
    public PreferenceDto updatePreferences(PreferenceDto dto) {
        llmRouterService.resolveClient(dto.defaultProvider());
        AssistantPreference pref = preferenceRepository.findTopByOrderByIdAsc()
                .orElseGet(() -> {
                    AssistantPreference created = new AssistantPreference();
                    created.setUser(userRepository.findByUsername("local-user").orElse(null));
                    return created;
                });

        pref.setDefaultProvider(dto.defaultProvider().trim().toLowerCase());
        pref.setDefaultModel(dto.defaultModel().trim());
        pref.setResponseLanguage(dto.responseLanguage().trim());
        pref.setSystemStyle(dto.systemStyle().trim());
        pref.setVoiceEnabled(dto.voiceEnabled());
        preferenceRepository.save(pref);

        List<ModelConfiguration> allModels = modelConfigurationRepository.findAll();
        for (ModelConfiguration m : allModels) {
            boolean match = m.getProvider().equalsIgnoreCase(pref.getDefaultProvider())
                    && m.getModelId().equalsIgnoreCase(pref.getDefaultModel());
            if (m.isDefault() != match) {
                m.setDefault(match);
                modelConfigurationRepository.save(m);
            }
        }

        return getPreferences();
    }

    private List<ChatMessage> loadRecentHistory(String sessionId) {
        List<ChatMessage> all = messageRepository.findBySessionIdOrderByCreatedAtAscIdAsc(sessionId);
        int limit = Math.max(2, llmProperties.getMaxContextMessages());
        if (all.size() <= limit) {
            return all;
        }
        return all.subList(all.size() - limit, all.size());
    }

    private String buildSystemInstruction(String prompt, String requestedLanguage, String customSystemPrompt) {
        PreferenceDto prefs = getPreferences();
        return promptIntelligence.buildSystemInstruction(
                prompt,
                requestedLanguage,
                prefs.responseLanguage(),
                prefs.systemStyle(),
                customSystemPrompt
        );
    }

    private String deriveTitle(String prompt) {
        String singleLine = prompt.replaceAll("\\s+", " ").trim();
        if (singleLine.length() <= 64) {
            return singleLine;
        }
        return singleLine.substring(0, 61) + "...";
    }
}
