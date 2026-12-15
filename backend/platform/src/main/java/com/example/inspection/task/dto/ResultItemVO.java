package com.example.inspection.task.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Data
public class ResultItemVO {

    private Long id;
    private Integer seq;
    private Long pointId;
    private String pointName;
    private String pointType;
    private String valueType;
    private String unit;
    private BigDecimal normalMin;
    private BigDecimal normalMax;
    private BigDecimal criticalMin;
    private BigDecimal criticalMax;
    private Integer expectedValue;
    private Boolean captureImage;
    private Integer dwellSeconds;
    private String status;
    private BigDecimal readingValue;
    private Boolean isAbnormal;
    private String abnormalReason;
    private List<ImageVO> images;
    private LocalDateTime executedAt;
}
