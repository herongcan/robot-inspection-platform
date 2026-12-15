package com.example.inspection.route;

import com.example.inspection.common.ApiResponse;
import com.example.inspection.common.PageResult;
import com.example.inspection.route.dto.RouteDetailVO;
import com.example.inspection.route.dto.RouteRequest;
import com.example.inspection.route.dto.RouteVO;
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
@RequestMapping("/api/routes")
@RequiredArgsConstructor
public class RouteController {

    private final RouteService routeService;

    @GetMapping
    @PreAuthorize("hasAuthority('route:read')")
    public ApiResponse<PageResult<RouteVO>> list(
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "10") long size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Boolean enabled) {
        return ApiResponse.ok(routeService.list(page, size, keyword, enabled));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('route:read')")
    public ApiResponse<RouteDetailVO> get(@PathVariable Long id) {
        return ApiResponse.ok(routeService.get(id));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('route:write')")
    public ApiResponse<RouteDetailVO> create(@Valid @RequestBody RouteRequest request) {
        return ApiResponse.ok(routeService.create(request));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('route:write')")
    public ApiResponse<RouteDetailVO> update(@PathVariable Long id, @Valid @RequestBody RouteRequest request) {
        return ApiResponse.ok(routeService.update(id, request));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('route:write')")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        routeService.delete(id);
        return ApiResponse.ok();
    }
}
