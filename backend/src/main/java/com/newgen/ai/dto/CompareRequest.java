package com.newgen.ai.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;

public record CompareRequest(
        @NotBlank(message = "Prompt cannot be empty") @Size(max = 12000) String prompt,
        @Size(max = 40) String language,
        List<ModelTarget> targets
) {
    public record ModelTarget(
            @NotBlank @Size(max = 40) String provider,
            @Size(max = 100) String model
    ) {}
}
