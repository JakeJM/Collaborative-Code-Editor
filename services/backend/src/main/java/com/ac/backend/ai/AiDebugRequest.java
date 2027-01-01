package com.ac.backend.ai;

import java.util.List;

public record AiDebugRequest(
        String requestId,
        String roomId,
        String language,
        List<AiFile> files,
        String stackTrace,
        Integer maxIterations
) {}
