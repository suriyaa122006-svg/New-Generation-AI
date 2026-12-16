package com.newgen.ai.dto;

import java.util.List;

public record ModelsResponse(
        String defaultProvider,
        String defaultModel,
        List<ProviderStatusDto> providers,
        List<ModelInfoDto> models
) {
    public record ProviderStatusDto(
            String provider,
            String displayName,
            boolean configured,
            String defaultModel,
            String statusMessage
    ) {}

    public record ModelInfoDto(
            String provider,
            String providerLabel,
            String modelId,
            String displayName,
            boolean configured,
            boolean isDefault
    ) {}
}
