package com.example.inspection.point;

import com.example.inspection.common.ApiResponse;
import com.example.inspection.common.PageResult;
import com.example.inspection.point.dto.PointRequest;
import com.example.inspection.point.dto.PointVO;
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

import java.util.List;

@RestController
@RequestMapping("/api/points")
@RequiredArgsConstructor
public class PointController {

    private final PointService pointService;

    @GetMapping
    @PreAuthorize("hasAuthority('point:read')")
    public ApiResponse<PageResult<PointVO>> list(
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "10") long size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String pointType,
            @RequestParam(required = false) Boolean enabled) {
        return ApiResponse.ok(pointService.list(page, size, keyword, pointType, enabled));
    }

    @GetMapping("/types")
    @PreAuthorize("hasAuthority('point:read')")
    public ApiResponse<List<String>> types() {
        return ApiResponse.ok(pointService.types());
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('point:read')")
    public ApiResponse<PointVO> get(@PathVariable Long id) {
        return ApiResponse.ok(pointService.get(id));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('point:write')")
    public ApiResponse<PointVO> create(@Valid @RequestBody PointRequest request) {
        return ApiResponse.ok(pointService.create(request));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('point:write')")
    public ApiResponse<PointVO> update(@PathVariable Long id, @Valid @RequestBody PointRequest request) {
        return ApiResponse.ok(pointService.update(id, request));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('point:write')")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        pointService.delete(id);
        return ApiResponse.ok();
    }
}
