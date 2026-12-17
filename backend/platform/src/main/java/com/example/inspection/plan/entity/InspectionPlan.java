package com.example.inspection.plan.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("inspection_plan")
public class InspectionPlan {

    /** 主键 ID */
    @TableId(type = IdType.AUTO)
    private Long id;
    /** 计划名称 */
    private String name;
    /** 巡检路线 ID */
    private Long routeId;
    /** 6 位 Spring cron 表达式：秒 分 时 日 月 周 */
    private String cron;
    /** 是否启用：1 启用 0 停用 */
    private Integer enabled;
    /** 下一次触发时间 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private LocalDateTime nextFireAt;
    /** 最近触发时间 */
    private LocalDateTime lastFiredAt;
    /** 最近一次触发结果或跳过原因 */
    private String lastResult;
    /** 创建人用户 ID */
    private Long createdBy;
    /** 创建时间 */
    private LocalDateTime createdAt;
    /** 更新时间 */
    private LocalDateTime updatedAt;
}
