package com.example.inspection.alarm.engine;

import com.example.inspection.common.enums.AlarmLevel;
import com.example.inspection.task.entity.TaskResult;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AlarmEngineTest {

    private final AlarmEngine engine = new AlarmEngine();

    private TaskResult number(BigDecimal normalMin, BigDecimal normalMax, BigDecimal criticalMin, BigDecimal criticalMax) {
        TaskResult result = new TaskResult();
        result.setPointName("温度测点");
        result.setPointType("表计读数");
        result.setValueType("NUMBER");
        result.setUnit("℃");
        result.setNormalMin(normalMin);
        result.setNormalMax(normalMax);
        result.setCriticalMin(criticalMin);
        result.setCriticalMax(criticalMax);
        return result;
    }

    private TaskResult bool(Integer expected) {
        TaskResult result = new TaskResult();
        result.setPointName("柜门");
        result.setPointType("设备状态");
        result.setValueType("BOOLEAN");
        result.setExpectedValue(expected);
        return result;
    }

    @Test
    void numberWithinNormalRangeIsNormal() {
        AlarmEvaluation evaluation = engine.evaluate(
                number(BigDecimal.ZERO, new BigDecimal("80"), BigDecimal.ZERO, new BigDecimal("100")),
                new BigDecimal("50.0"));
        assertFalse(evaluation.abnormal());
        assertNull(evaluation.level());
    }

    @Test
    void numberOutsideNormalButInsideCriticalIsWarning() {
        AlarmEvaluation evaluation = engine.evaluate(
                number(BigDecimal.ZERO, new BigDecimal("80"), BigDecimal.ZERO, new BigDecimal("100")),
                new BigDecimal("95.3"));
        assertTrue(evaluation.abnormal());
        assertEquals(AlarmLevel.WARNING, evaluation.level());
        assertTrue(evaluation.abnormalReason().contains("读数 95.300 超出正常范围 [0.000, 80.000]"));
        assertTrue(evaluation.description().contains("95.300℃"));
        assertEquals("温度测点 读数异常", evaluation.title());
    }

    @Test
    void numberOutsideCriticalRangeIsCritical() {
        AlarmEvaluation evaluation = engine.evaluate(
                number(BigDecimal.ZERO, new BigDecimal("80"), BigDecimal.ZERO, new BigDecimal("100")),
                new BigDecimal("105"));
        assertTrue(evaluation.abnormal());
        assertEquals(AlarmLevel.CRITICAL, evaluation.level());
        assertTrue(evaluation.abnormalReason().contains("超出临界范围 [0.000, 100.000]"));
        assertEquals("读数 105.000 超出临界范围 [0.000, 100.000]", evaluation.abnormalReason());
        assertTrue(evaluation.description().contains("105.000℃"));
    }

    @Test
    void numberWithOnlyUpperNormalBoundFlagsBelowMinimumAsWarning() {
        AlarmEvaluation evaluation = engine.evaluate(
                number(BigDecimal.ZERO, BigDecimal.ZERO, null, null),
                new BigDecimal("-0.001"));
        // normalMin == normalMax == 0 so -0.001 is below the normal minimum
        assertTrue(evaluation.abnormal());
        assertEquals(AlarmLevel.WARNING, evaluation.level());
        assertTrue(evaluation.abnormalReason().contains("读数 -0.001 超出正常范围 [0.000, 0.000]"));
    }

    @Test
    void numberWithoutThresholdsIsNeverAbnormal() {
        AlarmEvaluation evaluation = engine.evaluate(number(null, null, null, null), new BigDecimal("42"));
        assertFalse(evaluation.abnormal());
    }

    @Test
    void booleanMismatchIsWarning() {
        AlarmEvaluation evaluation = engine.evaluate(bool(1), BigDecimal.ZERO);
        assertTrue(evaluation.abnormal());
        assertEquals(AlarmLevel.WARNING, evaluation.level());
        assertEquals("状态读数 0 与期望值 1 不一致", evaluation.abnormalReason());
        assertEquals("柜门 状态异常", evaluation.title());
    }

    @Test
    void booleanMatchIsNormal() {
        AlarmEvaluation evaluation = engine.evaluate(bool(1), new BigDecimal("1.000"));
        assertFalse(evaluation.abnormal());
    }
}
