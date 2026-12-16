package com.newgen.ai.dto;

import jakarta.validation.constraints.Size;

public record ModelTestRequest(
        @Size(max = 40) String provider,
        @Size(max = 100) String model
) {}
