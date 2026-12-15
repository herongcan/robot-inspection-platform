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

    @TableId(type = IdType.AUTO)
    private Long id;
    private String code;
    private String name;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String model;
    private String accessToken;
    private Integer enabled;
    private String status;
    private Integer battery;
    private BigDecimal positionX;
    private BigDecimal positionY;
    private LocalDateTime lastHeartbeatAt;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String remark;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
