package com.ac.backend.bda;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.List;

@Component
@ConditionalOnProperty(name = "ac.bda.enabled", havingValue = "true")
public class HttpBdaContextClient implements BdaContextClient {

    private final RestClient client;

    public HttpBdaContextClient(@Value("${ac.bda.base-url}") String baseUrl) {
        this.client = RestClient.builder().baseUrl(baseUrl).build();
    }

    @Override
    public List<ErrorPattern> fetchErrorPatterns(String language, String errorSignature) {
        BdaErrorPatternsResponse response = client.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/api/v1/bda/error-patterns")
                        .queryParam("language", language == null ? "" : language)
                        .queryParam("signature", errorSignature == null ? "" : errorSignature)
                        .build())
                .retrieve()
                .body(BdaErrorPatternsResponse.class);
        return response == null || response.patterns() == null ? List.of() : response.patterns();
    }
}
