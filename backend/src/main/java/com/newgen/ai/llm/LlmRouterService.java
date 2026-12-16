package com.newgen.ai.llm;

import com.newgen.ai.dto.CompareRequest;
import com.newgen.ai.dto.CompareResponse;
import com.newgen.ai.dto.ModelTestResponse;
import com.newgen.ai.dto.ModelsResponse;
import com.newgen.ai.entity.AssistantPreference;
import com.newgen.ai.entity.ChatMessage;
import com.newgen.ai.entity.ModelConfiguration;
import com.newgen.ai.repository.AssistantPreferenceRepository;
import com.newgen.ai.repository.ModelConfigurationRepository;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

@Service
public class LlmRouterService {

    private final Map<String, LlmProviderClient> clients = new LinkedHashMap<>();
    private final ModelConfigurationRepository modelRepository;
    private final AssistantPreferenceRepository preferenceRepository;

    public LlmRouterService(
            List<LlmProviderClient> providerClients,
            ModelConfigurationRepository modelRepository,
            AssistantPreferenceRepository preferenceRepository
    ) {
        for (LlmProviderClient client : providerClients) {
            clients.put(client.getProviderKey().toLowerCase(Locale.ROOT), client);
        }
        this.modelRepository = modelRepository;
        this.preferenceRepository = preferenceRepository;
    }

    public LlmProviderClient resolveClient(String providerKey) {
        String key = (providerKey == null || providerKey.isBlank())
                ? getDefaultProvider()
                : providerKey.trim().toLowerCase(Locale.ROOT);
        LlmProviderClient client = clients.get(key);
        if (client == null) {
            throw new LlmProviderException("Unsupported LLM provider: " + key, 400, false);
        }
        return client;
    }

    public String resolveModel(LlmProviderClient client, String requestedModel) {
        if (requestedModel != null && !requestedModel.isBlank()) {
            return requestedModel.trim();
        }
        Optional<AssistantPreference> pref = preferenceRepository.findTopByOrderByIdAsc();
        if (pref.isPresent() && client.getProviderKey().equalsIgnoreCase(pref.get().getDefaultProvider())) {
            String prefModel = pref.get().getDefaultModel();
            if (prefModel != null && !prefModel.isBlank()) {
                return prefModel.trim();
            }
        }
        return client.getDefaultModel();
    }

    public String getDefaultProvider() {
        return preferenceRepository.findTopByOrderByIdAsc()
                .map(AssistantPreference::getDefaultProvider)
                .filter(p -> p != null && !p.isBlank())
                .orElse("gemini");
    }

    public String getDefaultModel() {
        return preferenceRepository.findTopByOrderByIdAsc()
                .map(AssistantPreference::getDefaultModel)
                .filter(m -> m != null && !m.isBlank())
                .orElse("gemini-3.5-flash-lite");
    }

    public String generateReply(
            String providerKey,
            String model,
            List<ChatMessage> history,
            String prompt,
            String systemInstruction
    ) {
        LlmProviderClient client = resolveClient(providerKey);
        String targetModel = resolveModel(client, model);
        return client.generateReply(history, prompt, systemInstruction, targetModel);
    }

    public void streamReply(
            String providerKey,
            String model,
            List<ChatMessage> history,
            String prompt,
            String systemInstruction,
            Consumer<String> onChunk
    ) {
        LlmProviderClient client = resolveClient(providerKey);
        String targetModel = resolveModel(client, model);
        client.streamReply(history, prompt, systemInstruction, targetModel, onChunk);
    }

    public ModelsResponse getModelsOverview() {
        String defProvider = getDefaultProvider();
        String defModel = getDefaultModel();

        List<ModelsResponse.ProviderStatusDto> providerDtos = clients.values().stream()
                .map(c -> new ModelsResponse.ProviderStatusDto(
                        c.getProviderKey(),
                        c.getDisplayName(),
                        c.isConfigured(),
                        c.getDefaultModel(),
                        c.getConfigurationHint()
                ))
                .toList();

        List<ModelConfiguration> dbModels = modelRepository.findByEnabledTrueOrderByIdAsc();
        List<ModelsResponse.ModelInfoDto> modelDtos = new ArrayList<>();

        if (!dbModels.isEmpty()) {
            for (ModelConfiguration m : dbModels) {
                LlmProviderClient c = clients.get(m.getProvider().toLowerCase(Locale.ROOT));
                boolean configured = c != null && c.isConfigured();
                String providerLabel = c != null ? c.getDisplayName() : m.getProvider();
                boolean isDefault = m.getProvider().equalsIgnoreCase(defProvider) && m.getModelId().equalsIgnoreCase(defModel);
                modelDtos.add(new ModelsResponse.ModelInfoDto(
                        m.getProvider(),
                        providerLabel,
                        m.getModelId(),
                        m.getDisplayName(),
                        configured,
                        isDefault
                ));
            }
        } else {
            for (LlmProviderClient c : clients.values()) {
                for (String mId : c.getSupportedModels()) {
                    boolean isDefault = c.getProviderKey().equalsIgnoreCase(defProvider) && mId.equalsIgnoreCase(defModel);
                    modelDtos.add(new ModelsResponse.ModelInfoDto(
                            c.getProviderKey(),
                            c.getDisplayName(),
                            mId,
                            mId,
                            c.isConfigured(),
                            isDefault
                    ));
                }
            }
        }

        return new ModelsResponse(defProvider, defModel, providerDtos, modelDtos);
    }

    public ModelTestResponse testConnection(String providerKey, String requestedModel) {
        LlmProviderClient client = resolveClient(providerKey);
        String targetModel = resolveModel(client, requestedModel);

        if (!client.isConfigured()) {
            return new ModelTestResponse(
                    "unconfigured",
                    client.getProviderKey(),
                    targetModel,
                    false,
                    false,
                    0,
                    client.getConfigurationHint(),
                    null
            );
        }

        long start = System.currentTimeMillis();
        try {
            String reply = client.generateReply(
                    List.of(),
                    "Reply with exactly: Connection successful.",
                    "You are verifying API connectivity. Keep your reply under 10 words.",
                    targetModel
            );
            long latency = System.currentTimeMillis() - start;
            return new ModelTestResponse(
                    "connected",
                    client.getProviderKey(),
                    targetModel,
                    true,
                    true,
                    latency,
                    "Connected to " + client.getDisplayName() + " (" + targetModel + ") in " + latency + " ms.",
                    reply
            );
        } catch (LlmProviderException ex) {
            long latency = System.currentTimeMillis() - start;
            return new ModelTestResponse(
                    "error",
                    client.getProviderKey(),
                    targetModel,
                    true,
                    false,
                    latency,
                    ex.getMessage(),
                    null
            );
        }
    }

    public CompareResponse compareModels(CompareRequest request, String systemInstruction) {
        List<CompareRequest.ModelTarget> targets = request.targets();
        if (targets == null || targets.isEmpty()) {
            targets = clients.values().stream()
                    .map(c -> new CompareRequest.ModelTarget(c.getProviderKey(), c.getDefaultModel()))
                    .toList();
        }

        List<CompletableFuture<CompareResponse.ModelComparisonItem>> futures = targets.stream()
                .map(target -> CompletableFuture.supplyAsync(() -> runSingleComparison(target, request.prompt(), systemInstruction)))
                .toList();

        List<CompareResponse.ModelComparisonItem> results = futures.stream()
                .map(CompletableFuture::join)
                .toList();

        return new CompareResponse("success", request.prompt(), results);
    }

    private CompareResponse.ModelComparisonItem runSingleComparison(
            CompareRequest.ModelTarget target,
            String prompt,
            String systemInstruction
    ) {
        LlmProviderClient client;
        try {
            client = resolveClient(target.provider());
        } catch (LlmProviderException ex) {
            return new CompareResponse.ModelComparisonItem(
                    target.provider(),
                    target.provider(),
                    target.model() != null ? target.model() : "",
                    "error",
                    false,
                    0,
                    null,
                    ex.getMessage()
            );
        }

        String targetModel = resolveModel(client, target.model());
        if (!client.isConfigured()) {
            return new CompareResponse.ModelComparisonItem(
                    client.getProviderKey(),
                    client.getDisplayName(),
                    targetModel,
                    "unconfigured",
                    false,
                    0,
                    null,
                    client.getConfigurationHint()
            );
        }

        long start = System.currentTimeMillis();
        try {
            String answer = client.generateReply(List.of(), prompt, systemInstruction, targetModel);
            long latency = System.currentTimeMillis() - start;
            return new CompareResponse.ModelComparisonItem(
                    client.getProviderKey(),
                    client.getDisplayName(),
                    targetModel,
                    "success",
                    true,
                    latency,
                    answer,
                    null
            );
        } catch (LlmProviderException ex) {
            long latency = System.currentTimeMillis() - start;
            return new CompareResponse.ModelComparisonItem(
                    client.getProviderKey(),
                    client.getDisplayName(),
                    targetModel,
                    "error",
                    true,
                    latency,
                    null,
                    ex.getMessage()
            );
        }
    }
}
