package com.example.inspection.alarm.engine;

import com.example.inspection.alarm.entity.Alarm;
import com.example.inspection.common.enums.AlarmLevel;
import com.example.inspection.common.enums.ValueType;
import com.example.inspection.task.entity.TaskResult;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Pure rule evaluator: task-result snapshot + reported reading -> evaluation.
 * It never touches the database and never decides the alarm lifecycle.
 */
@Component
public class AlarmEngine {

    public AlarmEvaluation evaluate(TaskResult snapshot, BigDecimal reading) {
        if (snapshot == null || reading == null) {
            return AlarmEvaluation.normal();
        }
        if (ValueType.BOOLEAN.name().equals(snapshot.getValueType())) {
            return evaluateBoolean(snapshot, reading);
        }
        return evaluateNumber(snapshot, reading);
    }

    private AlarmEvaluation evaluateNumber(TaskResult snapshot, BigDecimal reading) {
        BigDecimal criticalMin = snapshot.getCriticalMin();
        BigDecimal criticalMax = snapshot.getCriticalMax();
        BigDecimal normalMin = snapshot.getNormalMin();
        BigDecimal normalMax = snapshot.getNormalMax();

        boolean criticalHit = (criticalMin != null && reading.compareTo(criticalMin) < 0)
                || (criticalMax != null && reading.compareTo(criticalMax) > 0);
        if (criticalHit) {
            String reason = "读数 " + format(reading) + " 超出临界范围 " + range(criticalMin, criticalMax);
            return AlarmEvaluation.abnormal(AlarmLevel.CRITICAL, reason,
                    snapshot.getPointName() + " 读数异常",
                    withUnit("读数 " + format(reading), snapshot) + " 超出临界范围 " + range(criticalMin, criticalMax));
        }
        boolean normalHit = (normalMin != null && reading.compareTo(normalMin) < 0)
                || (normalMax != null && reading.compareTo(normalMax) > 0);
        if (normalHit) {
            String reason = "读数 " + format(reading) + " 超出正常范围 " + range(normalMin, normalMax);
            return AlarmEvaluation.abnormal(AlarmLevel.WARNING, reason,
                    snapshot.getPointName() + " 读数异常",
                    withUnit("读数 " + format(reading), snapshot) + " 超出正常范围 " + range(normalMin, normalMax));
        }
        return AlarmEvaluation.normal();
    }

    private AlarmEvaluation evaluateBoolean(TaskResult snapshot, BigDecimal reading) {
        Integer expected = snapshot.getExpectedValue();
        if (expected == null || reading.compareTo(BigDecimal.valueOf(expected)) == 0) {
            return AlarmEvaluation.normal();
        }
        String readingText = reading.stripTrailingZeros().toPlainString();
        String reason = "状态读数 " + readingText + " 与期望值 " + expected + " 不一致";
        return AlarmEvaluation.abnormal(AlarmLevel.WARNING, reason,
                snapshot.getPointName() + " 状态异常",
                "状态读数 " + readingText + " 与期望值 " + expected + " 不一致");
    }

    private String format(BigDecimal value) {
        return value.setScale(3, RoundingMode.HALF_UP).toPlainString();
    }

    private String range(BigDecimal min, BigDecimal max) {
        return "[" + (min == null ? "-∞" : format(min)) + ", " + (max == null ? "+∞" : format(max)) + "]";
    }

    private String withUnit(String prefix, TaskResult snapshot) {
        if (snapshot.getUnit() != null && !snapshot.getUnit().isBlank()) {
            return prefix + snapshot.getUnit();
        }
        return prefix;
    }
}
