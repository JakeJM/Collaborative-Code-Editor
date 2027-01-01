package com.ac.backend.bda;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@ConditionalOnProperty(name = "ac.bda.enabled", havingValue = "false", matchIfMissing = true)
public class StubBdaContextClient implements BdaContextClient {

    @Override
    public List<ErrorPattern> fetchErrorPatterns(String language, String errorSignature) {
        return List.of();
    }
}
