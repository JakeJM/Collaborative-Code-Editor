package com.ac.backend.ai;

import com.ac.backend.bda.BdaContextClient;
import com.ac.backend.bda.ErrorPattern;
import com.ac.backend.telemetry.TelemetryEvent;
import com.ac.backend.telemetry.TelemetryPublisher;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

@Service
public class RepairOrchestratorService {

    private final AiRepairClient aiClient;
    private final BdaContextClient bdaClient;
    private final TelemetryPublisher telemetry;
    private final boolean enabled;

    public RepairOrchestratorService(
            AiRepairClient aiClient,
            BdaContextClient bdaClient,
            TelemetryPublisher telemetry,
            @Value("${ac.ai.enabled:false}") boolean enabled) {
        this.aiClient = aiClient;
        this.bdaClient = bdaClient;
        this.telemetry = telemetry;
        this.enabled = enabled;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public AiDebugResponse debug(AiDebugRequest request, Jwt jwt) {
        if (!enabled) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "AI_DISABLED");
        }

        String requestId = request.requestId() == null || request.requestId().isBlank()
                ? "ai-" + UUID.randomUUID()
                : request.requestId();
        String userId = jwt != null ? jwt.getClaimAsString("email") : null;

        String signature = Integer.toHexString(Objects.hash(
                request.language(),
                request.stackTrace(),
                request.files() == null ? 0 : request.files().size()));

        List<ErrorPattern> context = List.of();
        try {
            context = bdaClient.fetchErrorPatterns(request.language(), signature);
        } catch (Exception ignored) {
            // BDA unavailable must not break AI debugging.
        }

        AiRepairResult result = aiClient.analyze(request, context);
        int iterations = Math.max(1, Math.min(result.iterations(), 3));
        AiValidation validation = new AiValidation(
                result.compileOk(),
                result.testOk(),
                result.exitCode(),
                result.stderr(),
                result.stdout()
        );

        telemetry.publish(new TelemetryEvent(
                UUID.randomUUID().toString(),
                "ai.repair.completed",
                request.roomId(),
                userId,
                Instant.now(),
                Map.of(
                        "requestId", requestId,
                        "language", request.language(),
                        "iterations", iterations,
                        "status", validation.compileOk() && validation.testOk()
                                ? "VERIFIED" : "UNVERIFIED"
                )
        ));

        return new AiDebugResponse(
                requestId,
                validation.compileOk() && validation.testOk() ? "VERIFIED" : "UNVERIFIED",
                result.rootCause(),
                result.explanation(),
                result.unifiedDiff(),
                iterations,
                validation
        );
    }
}
