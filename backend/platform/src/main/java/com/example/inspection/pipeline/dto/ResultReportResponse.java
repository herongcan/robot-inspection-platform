package com.example.inspection.pipeline.dto;

public record ResultReportResponse(
        Integer seq,
        Boolean isAbnormal,
        String taskStatus,
        Integer completedPoints,
        Integer totalPoints,
        Integer nextSeq
) {
}
