package com.ac.backend.ai;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/ai")
public class RepairOrchestratorController {

    private final RepairOrchestratorService service;

    public RepairOrchestratorController(RepairOrchestratorService service) {
        this.service = service;
    }

    @PostMapping("/debug")
    public ResponseEntity<?> debug(@RequestBody AiDebugRequest request,
                                   @AuthenticationPrincipal Jwt jwt) {
        if (!service.isEnabled()) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(Map.of("code", "AI_DISABLED", "message", "AI debugging unavailable"));
        }
        try {
            return ResponseEntity.ok(service.debug(request, jwt));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(Map.of("code", "AI_UNAVAILABLE", "message", e.getMessage()));
        }
    }
}
