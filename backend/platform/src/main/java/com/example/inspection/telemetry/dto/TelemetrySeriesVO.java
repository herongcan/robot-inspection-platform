package com.example.inspection.telemetry.dto;

import java.time.LocalDateTime;
import java.util.List;

public record TelemetrySeriesVO(
        Long robotId,
        String interval,
        LocalDateTime from,
        LocalDateTime to,
        List<TelemetryPointVO> points
) {
}
