package com.example.inspection.dashboard;

import com.example.inspection.common.ApiResponse;
import com.example.inspection.dashboard.dto.AlarmTrendPoint;
import com.example.inspection.dashboard.dto.DashboardOverviewVO;
import com.example.inspection.dashboard.dto.TaskTrendPoint;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/dashboard")
@RequiredArgsConstructor
public class DashboardController {

    private final DashboardService dashboardService;

    @GetMapping("/overview")
    @PreAuthorize("hasAuthority('dashboard:read')")
    public ApiResponse<DashboardOverviewVO> overview() {
        return ApiResponse.ok(dashboardService.overview());
    }

    @GetMapping("/alarm-trend")
    @PreAuthorize("hasAuthority('dashboard:read')")
    public ApiResponse<List<AlarmTrendPoint>> alarmTrend(@RequestParam(defaultValue = "7") int days) {
        return ApiResponse.ok(dashboardService.alarmTrend(days));
    }

    @GetMapping("/task-trend")
    @PreAuthorize("hasAuthority('dashboard:read')")
    public ApiResponse<List<TaskTrendPoint>> taskTrend(@RequestParam(defaultValue = "7") int days) {
        return ApiResponse.ok(dashboardService.taskTrend(days));
    }
}
