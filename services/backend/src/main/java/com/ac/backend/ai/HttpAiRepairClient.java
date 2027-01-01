package com.ac.backend.ai;

import com.ac.backend.bda.ErrorPattern;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

@Component
@ConditionalOnProperty(name = "ac.ai.stub", havingValue = "false")
public class HttpAiRepairClient implements AiRepairClient {

    private final RestClient client;
    private final ObjectMapper mapper;

    public HttpAiRepairClient(@Value("${ac.ai.base-url}") String baseUrl, ObjectMapper mapper) {
        this.client = RestClient.builder().baseUrl(baseUrl).build();
        this.mapper = mapper;
    }

    @Override
    public AiRepairResult analyze(AiDebugRequest request, List<ErrorPattern> bdaContext) {
        Map<String, Object> body = Map.of(
                "inputs", buildPrompt(request, bdaContext),
                "parameters", Map.of(
                        "max_new_tokens", 1024,
                        "temperature", 0.2,
                        "return_full_text", false
                )
        );

        String raw = client.post()
                .uri("/v1/repair/analyze")
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(String.class);

        return parse(raw);
    }

    private String buildPrompt(AiDebugRequest req, List<ErrorPattern> patterns) {
        StringBuilder sb = new StringBuilder();
        sb.append("Language: ").append(req.language()).append("\n");
        sb.append("Max iterations: ")
                .append(req.maxIterations() == null ? 3 : req.maxIterations())
                .append("\n");
        if (req.stackTrace() != null && !req.stackTrace().isBlank()) {
            sb.append("Stack trace:\n").append(req.stackTrace()).append("\n");
        }
        if (patterns != null && !patterns.isEmpty()) {
            sb.append("Historical error patterns:\n");
            for (ErrorPattern p : patterns) {
                sb.append("- ").append(p.signature())
                        .append(" count=").append(p.count()).append("\n");
            }
        }
        sb.append("Files:\n");
        if (req.files() != null) {
            for (AiFile f : req.files()) {
                sb.append("--- ").append(f.path()).append(" ---\n")
                        .append(f.content()).append("\n");
            }
        }
        sb.append("Return JSON with rootCause, unifiedDiff, explanation.");
        return sb.toString();
    }

    private AiRepairResult parse(String raw) {
        try {
            JsonNode root = mapper.readTree(raw);
            String text = null;

            if (root.isArray() && root.size() > 0) {
                text = root.get(0).path("generated_text").asText(null);
            } else if (root.has("generated_text")) {
                text = root.get("generated_text").asText(null);
            } else if (root.has("choices")
                    && root.path("choices").isArray()
                    && root.path("choices").size() > 0) {
                text = root.path("choices").get(0)
                        .path("message").path("content").asText(null);
            }

            if (text == null || text.isBlank()) {
                return new AiRepairResult(
                        "AI returned empty response", raw == null ? "" : raw,
                        "", 1, false, false, null, "", "");
            }

            try {
                JsonNode obj = mapper.readTree(text);
                return new AiRepairResult(
                        obj.path("rootCause").asText("AI did not return root cause"),
                        obj.path("explanation").asText("AI did not return explanation"),
                        obj.path("unifiedDiff").asText(""),
                        1,
                        obj.path("compileOk").asBoolean(false),
                        obj.path("testOk").asBoolean(false),
                        obj.has("exitCode") ? obj.path("exitCode").asInt() : null,
                        obj.path("stderr").asText(""),
                        obj.path("stdout").asText("")
                );
            } catch (Exception ignored) {
                return new AiRepairResult(
                        "AI returned non-JSON text", text, text,
                        1, false, false, null, "", "");
            }
        } catch (Exception e) {
            return new AiRepairResult(
                    "AI client parse error: " + e.getMessage(), "", "",
                    1, false, false, null, "", "");
        }
    }
}
