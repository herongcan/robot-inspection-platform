package com.example.inspection.commands.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("device_command")
public class DeviceCommand {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String commandNo;
    private Long robotId;
    private String type;
    private String params;
    private String status;
    private String resultMessage;
    private Long createdBy;
    private LocalDateTime sentAt;
    private LocalDateTime ackedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
