package com.example.inspection.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record UserCreateRequest(
        @NotBlank(message = "用户名不能为空")
        @Size(min = 3, max = 30, message = "用户名长度为 3-30 位")
        @Pattern(regexp = "^[A-Za-z0-9_]+$", message = "用户名只能包含字母、数字和下划线")
        String username,
        @NotBlank(message = "密码不能为空")
        @Size(min = 6, max = 32, message = "密码长度为 6-32 位")
        String password,
        @NotBlank(message = "显示名不能为空")
        @Size(max = 50, message = "显示名最多 50 位")
        String displayName,
        @NotBlank(message = "角色不能为空")
        String role
) {
}
