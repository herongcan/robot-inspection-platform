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

    @TableId(type = IdType.AUTO)
    private Long id;
    private String code;
    private String name;
    private String pointType;
    private String valueType;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String unit;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal normalMin;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal normalMax;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal criticalMin;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal criticalMax;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Integer expectedValue;
    private Integer captureImage;
    private BigDecimal positionX;
    private BigDecimal positionY;
    private Integer enabled;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String remark;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
