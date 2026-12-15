package com.example.inspection.auth.dto;

import java.time.LocalDateTime;
import java.util.List;

public record UserInfo(
        Long id,
        String username,
        String displayName,
        String role,
        Integer status,
        LocalDateTime lastLoginAt,
        List<String> permissions
) {
}
