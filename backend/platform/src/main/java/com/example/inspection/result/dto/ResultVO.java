package com.example.inspection.result.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class ResultVO {

    private Long id;
    private Long taskId;
    private String taskNo;
    private String taskName;
    private Long robotId;
    private String robotName;
    private Long pointId;
    private String pointName;
    private String pointType;
    private Integer seq;
    private String valueType;
    private String unit;
    private BigDecimal normalMin;
    private BigDecimal normalMax;
    private BigDecimal criticalMin;
    private BigDecimal criticalMax;
    private Integer expectedValue;
    private BigDecimal readingValue;
    private Boolean isAbnormal;
    private String abnormalReason;
    private String imageUrl;
    private LocalDateTime executedAt;
}
