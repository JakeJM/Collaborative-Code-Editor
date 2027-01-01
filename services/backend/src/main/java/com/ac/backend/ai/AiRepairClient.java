package com.ac.backend.ai;

import com.ac.backend.bda.ErrorPattern;

import java.util.List;

public interface AiRepairClient {
    AiRepairResult analyze(AiDebugRequest request, List<ErrorPattern> bdaContext);
}
