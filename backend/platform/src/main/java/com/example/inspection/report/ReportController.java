package com.example.inspection.report;

import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

@RestController
@RequestMapping("/api/reports")
@RequiredArgsConstructor
public class ReportController {

    private static final MediaType XLSX = MediaType.parseMediaType(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
    private static final DateTimeFormatter FILE_DATE = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final ReportService reportService;

    @GetMapping("/results/export")
    @PreAuthorize("hasAuthority('report:export')")
    public ResponseEntity<byte[]> exportResults(
            @RequestParam(required = false) Long pointId,
            @RequestParam(required = false) Long robotId,
            @RequestParam(required = false) Long taskId,
            @RequestParam(required = false) Boolean abnormal,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateTo,
            @RequestParam(required = false) String keyword) {
        byte[] content = reportService.exportResults(pointId, robotId, taskId, abnormal, dateFrom, dateTo, keyword);
        return ResponseEntity.ok()
                .contentType(XLSX)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"inspection-results-" + LocalDate.now().format(FILE_DATE) + ".xlsx\"")
                .body(content);
    }

    @GetMapping("/alarms/export")
    @PreAuthorize("hasAuthority('report:export')")
    public ResponseEntity<byte[]> exportAlarms(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String level,
            @RequestParam(required = false) Long robotId,
            @RequestParam(required = false) Long pointId,
            @RequestParam(required = false) Long taskId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateTo,
            @RequestParam(required = false) String keyword) {
        byte[] content = reportService.exportAlarms(status, level, robotId, pointId, taskId, dateFrom, dateTo, keyword);
        return ResponseEntity.ok()
                .contentType(XLSX)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"alarms-" + LocalDate.now().format(FILE_DATE) + ".xlsx\"")
                .body(content);
    }
}
