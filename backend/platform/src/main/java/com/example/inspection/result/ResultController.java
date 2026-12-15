package com.example.inspection.result;

import com.example.inspection.common.ApiResponse;
import com.example.inspection.common.PageResult;
import com.example.inspection.result.dto.ResultDetailVO;
import com.example.inspection.result.dto.ResultVO;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/results")
@RequiredArgsConstructor
public class ResultController {

    private final ResultService resultService;

    @GetMapping
    @PreAuthorize("hasAuthority('result:read')")
    public ApiResponse<PageResult<ResultVO>> list(
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "10") long size,
            @RequestParam(required = false) Long pointId,
            @RequestParam(required = false) Long robotId,
            @RequestParam(required = false) Long taskId,
            @RequestParam(required = false) Boolean abnormal,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateTo,
            @RequestParam(required = false) String keyword) {
        return ApiResponse.ok(resultService.list(page, size, pointId, robotId, taskId, abnormal,
                dateFrom, dateTo, keyword));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('result:read')")
    public ApiResponse<ResultDetailVO> detail(@PathVariable Long id) {
        return ApiResponse.ok(resultService.getDetail(id));
    }
}
