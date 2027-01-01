package com.ac.backend.telemetry;

import java.time.Instant;
import java.util.Map;

public record TelemetryEvent(
        String eventId,
        String eventType,
        String roomId,
        String userId,
        Instant ts,
        Map<String, Object> payload
) {}
