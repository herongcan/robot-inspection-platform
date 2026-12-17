package com.example.inspection.robot.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RobotUpdateRequest(
        @NotBlank(message = "机器人编号不能为空")
        @Size(max = 50, message = "机器人编号最多 50 位")
        @Pattern(regexp = "^[A-Za-z0-9_-]+$", message = "机器人编号只能包含字母、数字、- 和 _")
        String code,
        @NotBlank(message = "机器人名称不能为空")
        @Size(max = 100, message = "机器人名称最多 100 位")
        String name,
        @Size(max = 100, message = "型号最多 100 位")
        String model,
        @Size(max = 20, message = "设备协议最多 20 位")
        String protocol,
        @Size(max = 255, message = "备注最多 255 位")
        String remark,
        @NotNull(message = "启用状态不能为空")
        Boolean enabled
) {
}
