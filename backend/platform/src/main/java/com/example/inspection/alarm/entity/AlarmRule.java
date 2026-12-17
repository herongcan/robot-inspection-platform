package com.example.inspection.alarm.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("alarm_rule")
public class AlarmRule {

    /** 主键 ID */
    @TableId(type = IdType.AUTO)
    private Long id;
    /** 规则名称 */
    private String name;
    /** 关联巡检点位 ID */
    private Long pointId;
    /** 比较运算符：GT / GTE / LT / LTE / EQ / NE */
    private String operator;
    /** 阈值 */
    private BigDecimal threshold;
    /** 告警级别：WARNING / CRITICAL */
    private String alarmLevel;
    /** 是否启用：1 启用 0 停用 */
    private Integer enabled;
    /** 备注 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String remark;
    /** 创建时间 */
    private LocalDateTime createdAt;
    /** 更新时间 */
    private LocalDateTime updatedAt;
}
