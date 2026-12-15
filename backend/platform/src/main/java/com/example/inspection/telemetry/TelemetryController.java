package com.example.inspection.telemetry;

import com.example.inspection.common.ApiResponse;
import com.example.inspection.telemetry.dto.TelemetrySeriesVO;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;

@RestController
@RequestMapping("/api/robots/{robotId}/telemetry")
@RequiredArgsConstructor
public class TelemetryController {

    private final TelemetryQueryService telemetryQueryService;

    @GetMapping
    @PreAuthorize("hasAuthority('robot:read')")
    public ApiResponse<TelemetrySeriesVO> query(
            @PathVariable Long robotId,
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime from,
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime to,
            @RequestParam(required = false, defaultValue = "1m") String interval) {
        return ApiResponse.ok(telemetryQueryService.query(robotId, from, to, interval));
    }
}
