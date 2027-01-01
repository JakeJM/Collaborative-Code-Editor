package com.ac.backend.ai;

public record AiValidation(
        boolean compileOk,
        boolean testOk,
        Integer exitCode,
        String stderr,
        String stdout
) {}
