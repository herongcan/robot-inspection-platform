package com.example.inspection.point.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class PointVO {

    private Long id;
    private String code;
    private String name;
    private String pointType;
    private String valueType;
    private String unit;
    private BigDecimal normalMin;
    private BigDecimal normalMax;
    private BigDecimal criticalMin;
    private BigDecimal criticalMax;
    private Integer expectedValue;
    private Boolean captureImage;
    private BigDecimal positionX;
    private BigDecimal positionY;
    private Boolean enabled;
    private String remark;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
