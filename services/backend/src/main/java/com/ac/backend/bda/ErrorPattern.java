package com.ac.backend.bda;

import java.util.List;

public record ErrorPattern(
        String signature,
        String language,
        long count,
        List<String> commonRootCauses,
        List<String> fixExamples,
        String lastSeen
) {}
