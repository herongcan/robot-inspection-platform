package com.example.inspection.plan;

import com.example.inspection.common.ApiResponse;
import com.example.inspection.common.PageResult;
import com.example.inspection.plan.dispatch.PlanDispatchService;
import com.example.inspection.plan.dto.PlanRequest;
import com.example.inspection.plan.dto.PlanVO;
import com.example.inspection.security.LoginUser;
import com.example.inspection.task.dto.TaskDetailVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/plans")
@RequiredArgsConstructor
public class PlanController {

    private final PlanService planService;
    private final PlanDispatchService planDispatchService;

    @GetMapping
    @PreAuthorize("hasAuthority('task:read')")
    public ApiResponse<PageResult<PlanVO>> list(
            @org.springframework.web.bind.annotation.RequestParam(defaultValue = "1") long page,
            @org.springframework.web.bind.annotation.RequestParam(defaultValue = "10") long size,
            @org.springframework.web.bind.annotation.RequestParam(required = false) String keyword,
            @org.springframework.web.bind.annotation.RequestParam(required = false) Boolean enabled) {
        return ApiResponse.ok(planService.list(page, size, keyword, enabled));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('task:read')")
    public ApiResponse<PlanVO> get(@PathVariable Long id) {
        return ApiResponse.ok(planService.get(id));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('task:write')")
    public ApiResponse<PlanVO> create(@Valid @RequestBody PlanRequest request,
                                      @AuthenticationPrincipal LoginUser currentUser) {
        return ApiResponse.ok(planService.create(request, currentUser));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('task:write')")
    public ApiResponse<PlanVO> update(@PathVariable Long id, @Valid @RequestBody PlanRequest request) {
        return ApiResponse.ok(planService.update(id, request));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('task:write')")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        planService.delete(id);
        return ApiResponse.ok();
    }

    @PostMapping("/{id}/run-now")
    @PreAuthorize("hasAuthority('task:write')")
    public ApiResponse<TaskDetailVO> runNow(@PathVariable Long id,
                                            @AuthenticationPrincipal LoginUser currentUser) {
        return ApiResponse.ok(planDispatchService.runNow(id, currentUser));
    }
}
