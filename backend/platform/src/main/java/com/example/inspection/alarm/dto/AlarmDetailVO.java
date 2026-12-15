package com.example.inspection.alarm.dto;

import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.util.List;

@Data
@EqualsAndHashCode(callSuper = true)
public class AlarmDetailVO extends AlarmVO {

    private BigDecimal normalMin;
    private BigDecimal normalMax;
    private BigDecimal criticalMin;
    private BigDecimal criticalMax;
    private String imageUrl;
    private List<AlarmHandleVO> handles;
}
