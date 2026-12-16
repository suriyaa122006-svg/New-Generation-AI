package com.newgen.ai.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PreferenceDto(
        @NotBlank @Size(max = 40) String defaultProvider,
        @NotBlank @Size(max = 100) String defaultModel,
        @NotBlank @Size(max = 40) String responseLanguage,
        @NotBlank @Size(max = 40) String systemStyle,
        boolean voiceEnabled
) {}
