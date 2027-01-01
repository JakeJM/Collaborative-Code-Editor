package com.ac.backend.ai;

public record AiDebugResponse(
        String requestId,
        String status,
        String rootCause,
        String explanation,
        String unifiedDiff,
        int iterations,
        AiValidation validation
) {}
