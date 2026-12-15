package com.example.inspection.monitor;

import com.example.inspection.common.ApiResponse;
import com.example.inspection.monitor.dto.MonitorOverviewVO;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/monitor")
@RequiredArgsConstructor
public class MonitorController {

    private final MonitorService monitorService;

    @GetMapping("/overview")
    @PreAuthorize("hasAuthority('monitor:read')")
    public ApiResponse<MonitorOverviewVO> overview() {
        return ApiResponse.ok(monitorService.overview());
    }
}
