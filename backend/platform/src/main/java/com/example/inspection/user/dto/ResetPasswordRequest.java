package com.example.inspection.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ResetPasswordRequest(
        @NotBlank(message = "新密码不能为空")
        @Size(min = 6, max = 32, message = "密码长度为 6-32 位")
        String newPassword
) {
}
