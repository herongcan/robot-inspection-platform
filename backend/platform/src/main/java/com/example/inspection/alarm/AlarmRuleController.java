package com.example.inspection.alarm;

import com.example.inspection.alarm.dto.AlarmRuleRequest;
import com.example.inspection.alarm.dto.AlarmRuleVO;
import com.example.inspection.common.ApiResponse;
import com.example.inspection.common.PageResult;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/alarm-rules")
@RequiredArgsConstructor
public class AlarmRuleController {

    private final AlarmRuleService ruleService;

    @GetMapping
    @PreAuthorize("hasAuthority('alarm:read')")
    public ApiResponse<PageResult<AlarmRuleVO>> list(
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "10") long size,
            @RequestParam(required = false) Long pointId,
            @RequestParam(required = false) Boolean enabled,
            @RequestParam(required = false) String keyword) {
        return ApiResponse.ok(ruleService.list(page, size, pointId, enabled, keyword));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('alarm:read')")
    public ApiResponse<AlarmRuleVO> get(@PathVariable Long id) {
        return ApiResponse.ok(ruleService.get(id));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('alarm:write')")
    public ApiResponse<AlarmRuleVO> create(@Valid @RequestBody AlarmRuleRequest request) {
        return ApiResponse.ok(ruleService.create(request));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('alarm:write')")
    public ApiResponse<AlarmRuleVO> update(@PathVariable Long id, @Valid @RequestBody AlarmRuleRequest request) {
        return ApiResponse.ok(ruleService.update(id, request));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('alarm:write')")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        ruleService.delete(id);
        return ApiResponse.ok();
    }
}
