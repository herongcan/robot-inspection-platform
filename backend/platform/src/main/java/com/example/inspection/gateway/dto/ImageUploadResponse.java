package com.example.inspection.gateway.dto;

import java.time.LocalDateTime;

public record ImageUploadResponse(Long id, String url, LocalDateTime capturedAt) {
}
