package com.example.inspection.task.dto;

import java.time.LocalDateTime;

public record ImageVO(Long id, String url, LocalDateTime capturedAt) {
}
