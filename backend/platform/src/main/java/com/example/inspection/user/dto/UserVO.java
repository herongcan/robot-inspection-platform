package com.example.inspection.user.dto;

import java.time.LocalDateTime;

public record UserVO(
        Long id,
        String username,
        String displayName,
        String role,
        Integer status,
        LocalDateTime lastLoginAt,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
}
