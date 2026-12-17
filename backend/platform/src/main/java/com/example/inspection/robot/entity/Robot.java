package com.example.inspection.robot.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("robot")
public class Robot {

    /** 主键 ID */
    @TableId(type = IdType.AUTO)
    private Long id;
    /** 机器人编号 */
    private String code;
    /** 机器人名称 */
    private String name;
    /** 型号 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String model;
    /** 设备接入协议：MQTT / HTTP / TCP */
    private String protocol;
    /** 设备接入令牌（X-Device-Token，创建时生成） */
    private String accessToken;
    /** 是否启用：1 启用 0 停用 */
    private Integer enabled;
    /** 机器人状态：ONLINE / OFFLINE / CHARGING / FAULT */
    private String status;
    /** 电量（0-100） */
    private Integer battery;
    /** 示意坐标 x（0-100） */
    private BigDecimal positionX;
    /** 示意坐标 y（0-100） */
    private BigDecimal positionY;
    /** 最近心跳时间 */
    private LocalDateTime lastHeartbeatAt;
    /** 备注 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String remark;
    /** 创建时间 */
    private LocalDateTime createdAt;
    /** 更新时间 */
    private LocalDateTime updatedAt;
}
