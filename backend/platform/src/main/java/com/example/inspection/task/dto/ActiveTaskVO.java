package com.example.inspection.task.dto;

public record ActiveTaskVO(
        Long id,
        String taskNo,
        String name,
        String status,
        Integer totalPoints,
        Integer completedPoints
) {
}
