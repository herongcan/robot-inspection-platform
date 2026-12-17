package com.example.inspection.gateway.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * HTTP 协议设备使用的指令 ACK 请求体。
 */
public record DeviceCommandAckRequest(
        @NotBlank(message = "ACK 状态不能为空")
        String status,
        @Size(max = 255, message = "结果说明最多 255 位")
        String message
) {
}
