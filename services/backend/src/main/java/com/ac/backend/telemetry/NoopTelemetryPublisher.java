package com.ac.backend.telemetry;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class NoopTelemetryPublisher implements TelemetryPublisher {

    private static final Logger log = LoggerFactory.getLogger(NoopTelemetryPublisher.class);

    @Override
    public void publish(TelemetryEvent event) {
        log.debug("telemetry(noop) eventType={} roomId={} userId={}",
                event.eventType(), event.roomId(), event.userId());
    }
}
