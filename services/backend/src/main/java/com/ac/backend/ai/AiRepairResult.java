package com.ac.backend.ai;

public record AiRepairResult(
        String rootCause,
        String explanation,
        String unifiedDiff,
        int iterations,
        boolean compileOk,
        boolean testOk,
        Integer exitCode,
        String stderr,
        String stdout
) {}
