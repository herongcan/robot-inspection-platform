package com.example.inspection.task;

import com.example.inspection.common.ApiResponse;
import com.example.inspection.common.PageResult;
import com.example.inspection.security.LoginUser;
import com.example.inspection.task.dto.CreateTaskRequest;
import com.example.inspection.task.dto.ProgressVO;
import com.example.inspection.task.dto.TaskDetailVO;
import com.example.inspection.task.dto.TaskVO;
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
@RequestMapping("/api/tasks")
@RequiredArgsConstructor
public class TaskController {

    private final TaskService taskService;

    @GetMapping
    @PreAuthorize("hasAuthority('task:read')")
    public ApiResponse<PageResult<TaskVO>> list(
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "10") long size,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long robotId,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateTo) {
        return ApiResponse.ok(taskService.list(page, size, status, robotId, keyword, dateFrom, dateTo));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('task:read')")
    public ApiResponse<TaskDetailVO> detail(@PathVariable Long id) {
        return ApiResponse.ok(taskService.getDetail(id));
    }

    @GetMapping("/{id}/progress")
    @PreAuthorize("hasAuthority('task:read')")
    public ApiResponse<ProgressVO> progress(@PathVariable Long id) {
        return ApiResponse.ok(taskService.getProgress(id));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('task:write')")
    public ApiResponse<TaskDetailVO> create(@Valid @RequestBody CreateTaskRequest request,
                                            @AuthenticationPrincipal LoginUser currentUser) {
        return ApiResponse.ok(taskService.create(request, currentUser));
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAuthority('task:write')")
    public ApiResponse<TaskVO> cancel(@PathVariable Long id) {
        return ApiResponse.ok(taskService.cancel(id));
    }
}
