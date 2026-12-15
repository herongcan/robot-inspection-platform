package com.example.inspection.task.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("task_result")
public class TaskResult {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long taskId;
    private Long pointId;
    private Integer seq;
    private String pointName;
    private String pointType;
    private String valueType;
    private String unit;
    private BigDecimal normalMin;
    private BigDecimal normalMax;
    private BigDecimal criticalMin;
    private BigDecimal criticalMax;
    private Integer expectedValue;
    private Integer captureImage;
    private Integer dwellSeconds;
    private String status;
    private BigDecimal readingValue;
    private Integer isAbnormal;
    private String abnormalReason;
    private LocalDateTime executedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
