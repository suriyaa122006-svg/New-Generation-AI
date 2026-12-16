package com.newgen.ai.dto;

import java.time.Instant;

public record ApiErrorResponse(
        String status,
        String error,
        String message,
        String path,
        Instant timestamp
) {}
