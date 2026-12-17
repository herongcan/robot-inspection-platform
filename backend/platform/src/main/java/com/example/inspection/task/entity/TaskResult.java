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

    /** 主键 ID */
    @TableId(type = IdType.AUTO)
    private Long id;
    /** 关联巡检任务 ID */
    private Long taskId;
    /** 关联巡检点位 ID */
    private Long pointId;
    /** 点位顺序（从 1 开始） */
    private Integer seq;
    /** 点位名称快照 */
    private String pointName;
    /** 点位类型快照 */
    private String pointType;
    /** 读数类型快照：NUMBER / BOOLEAN */
    private String valueType;
    /** 单位快照 */
    private String unit;
    /** 正常范围下限快照 */
    private BigDecimal normalMin;
    /** 正常范围上限快照 */
    private BigDecimal normalMax;
    /** 临界范围下限快照 */
    private BigDecimal criticalMin;
    /** 临界范围上限快照 */
    private BigDecimal criticalMax;
    /** BOOLEAN 类型点位的期望值快照 */
    private Integer expectedValue;
    /** 是否拍照快照 */
    private Integer captureImage;
    /** 停留秒数快照 */
    private Integer dwellSeconds;
    /** 结果状态：PENDING / RUNNING / DONE / SKIPPED */
    private String status;
    /** 实际读数 */
    private BigDecimal readingValue;
    /** 是否异常：1 异常 0 正常 */
    private Integer isAbnormal;
    /** 异常原因 */
    private String abnormalReason;
    /** 执行时间 */
    private LocalDateTime executedAt;
    /** 创建时间 */
    private LocalDateTime createdAt;
    /** 更新时间 */
    private LocalDateTime updatedAt;
}
