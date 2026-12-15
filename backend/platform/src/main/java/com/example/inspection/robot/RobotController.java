package com.example.inspection.robot;

import com.example.inspection.common.ApiResponse;
import com.example.inspection.common.PageResult;
import com.example.inspection.robot.dto.RobotCreateRequest;
import com.example.inspection.robot.dto.RobotTokenVO;
import com.example.inspection.robot.dto.RobotUpdateRequest;
import com.example.inspection.robot.dto.RobotVO;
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
@RequestMapping("/api/robots")
@RequiredArgsConstructor
public class RobotController {

    private final RobotService robotService;

    @GetMapping
    @PreAuthorize("hasAuthority('robot:read')")
    public ApiResponse<PageResult<RobotVO>> list(
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "10") long size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Boolean enabled) {
        return ApiResponse.ok(robotService.list(page, size, keyword, status, enabled));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('robot:read')")
    public ApiResponse<RobotVO> get(@PathVariable Long id) {
        return ApiResponse.ok(robotService.get(id));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('robot:write')")
    public ApiResponse<RobotVO> create(@Valid @RequestBody RobotCreateRequest request) {
        return ApiResponse.ok(robotService.create(request));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('robot:write')")
    public ApiResponse<RobotVO> update(@PathVariable Long id, @Valid @RequestBody RobotUpdateRequest request) {
        return ApiResponse.ok(robotService.update(id, request));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('robot:write')")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        robotService.delete(id);
        return ApiResponse.ok();
    }

    @PostMapping("/{id}/rotate-token")
    @PreAuthorize("hasAuthority('robot:write')")
    public ApiResponse<RobotTokenVO> rotateToken(@PathVariable Long id) {
        return ApiResponse.ok(robotService.rotateToken(id));
    }
}
