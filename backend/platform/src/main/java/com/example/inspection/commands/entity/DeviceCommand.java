package com.example.inspection.commands.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("device_command")
public class DeviceCommand {

    /** 主键 ID */
    @TableId(type = IdType.AUTO)
    private Long id;
    /** 指令编号，格式 C+yyyyMMddHHmmss+随机 */
    private String commandNo;
    /** 关联机器人 ID */
    private Long robotId;
    /** 指令类型：START_CHARGE / STOP_CHARGE */
    private String type;
    /** 扩展参数 JSON（MVP 可为空） */
    private String params;
    /** 指令状态：PENDING / SENT / ACKED / FAILED */
    private String status;
    /** ACK 结果或失败原因 */
    private String resultMessage;
    /** 下发人用户 ID */
    private Long createdBy;
    /** 指令发送时间 */
    private LocalDateTime sentAt;
    /** 设备 ACK 时间 */
    private LocalDateTime ackedAt;
    /** 创建时间 */
    private LocalDateTime createdAt;
    /** 更新时间 */
    private LocalDateTime updatedAt;
}
