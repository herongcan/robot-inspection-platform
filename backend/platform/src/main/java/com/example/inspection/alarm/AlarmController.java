package com.example.inspection.alarm;

import com.example.inspection.alarm.dto.AlarmAckRequest;
import com.example.inspection.alarm.dto.AlarmCloseRequest;
import com.example.inspection.alarm.dto.AlarmCommentRequest;
import com.example.inspection.alarm.dto.AlarmDetailVO;
import com.example.inspection.alarm.dto.AlarmVO;
import com.example.inspection.common.ApiResponse;
import com.example.inspection.common.PageResult;
import com.example.inspection.security.LoginUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/alarms")
@RequiredArgsConstructor
public class AlarmController {

    private final AlarmService alarmService;

    @GetMapping
    @PreAuthorize("hasAuthority('alarm:read')")
    public ApiResponse<PageResult<AlarmVO>> list(
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "10") long size,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String level,
            @RequestParam(required = false) Long robotId,
            @RequestParam(required = false) Long pointId,
            @RequestParam(required = false) Long taskId,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateTo) {
        return ApiResponse.ok(alarmService.list(page, size, status, level, robotId, pointId, taskId,
                keyword, dateFrom, dateTo));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('alarm:read')")
    public ApiResponse<AlarmDetailVO> detail(@PathVariable Long id) {
        return ApiResponse.ok(alarmService.getDetail(id));
    }

    @PostMapping("/{id}/acknowledge")
    @PreAuthorize("hasAuthority('alarm:write')")
    public ApiResponse<AlarmDetailVO> acknowledge(@PathVariable Long id,
                                                  @Valid @RequestBody(required = false) AlarmAckRequest request,
                                                  @AuthenticationPrincipal LoginUser user) {
        return ApiResponse.ok(alarmService.acknowledge(id, request == null ? null : request.comment(), user));
    }

    @PostMapping("/{id}/comments")
    @PreAuthorize("hasAuthority('alarm:write')")
    public ApiResponse<AlarmDetailVO> addComment(@PathVariable Long id,
                                                 @Valid @RequestBody AlarmCommentRequest request,
                                                 @AuthenticationPrincipal LoginUser user) {
        return ApiResponse.ok(alarmService.addComment(id, request.comment(), user));
    }

    @PostMapping("/{id}/close")
    @PreAuthorize("hasAuthority('alarm:write')")
    public ApiResponse<AlarmDetailVO> close(@PathVariable Long id,
                                            @Valid @RequestBody AlarmCloseRequest request,
                                            @AuthenticationPrincipal LoginUser user) {
        return ApiResponse.ok(alarmService.close(id, request.comment(), user));
    }
}
