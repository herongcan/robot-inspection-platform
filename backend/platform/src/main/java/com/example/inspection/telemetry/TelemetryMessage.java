package com.example.inspection.telemetry;

public record TelemetryMessage(
        Long robotId,
        String robotCode,
        String robotName,
        int battery,
        double positionX,
        double positionY,
        String status,
        Long taskId,
        long tsMillis
) {
}
