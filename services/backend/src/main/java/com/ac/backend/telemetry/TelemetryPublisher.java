package com.ac.backend.telemetry;

public interface TelemetryPublisher {
    void publish(TelemetryEvent event);
}
