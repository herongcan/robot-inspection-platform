package com.example.inspection.point.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("inspection_point")
public class InspectionPoint {

    /** 主键 ID */
    @TableId(type = IdType.AUTO)
    private Long id;
    /** 点位编号 */
    private String code;
    /** 点位名称 */
    private String name;
    /** 点位类型（如 表计读数 / 温湿度 / 设备状态） */
    private String pointType;
    /** 读数类型：NUMBER 数值 / BOOLEAN 开关量 */
    private String valueType;
    /** 读数单位 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String unit;
    /** 正常范围下限 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal normalMin;
    /** 正常范围上限 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal normalMax;
    /** 临界范围下限 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal criticalMin;
    /** 临界范围上限 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal criticalMax;
    /** BOOLEAN 类型点位的期望值：0 或 1 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Integer expectedValue;
    /** 是否拍照：1 拍照 0 不拍照 */
    private Integer captureImage;
    /** 示意坐标 x（0-100） */
    private BigDecimal positionX;
    /** 示意坐标 y（0-100） */
    private BigDecimal positionY;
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
