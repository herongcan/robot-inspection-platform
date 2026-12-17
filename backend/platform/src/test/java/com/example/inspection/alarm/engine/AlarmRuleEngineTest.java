package com.example.inspection.alarm.engine;

import com.example.inspection.alarm.entity.AlarmRule;
import com.example.inspection.common.enums.AlarmLevel;
import com.example.inspection.common.enums.RuleOperator;
import com.example.inspection.task.entity.TaskResult;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AlarmRuleEngineTest {

    private final AlarmRuleEngine engine = new AlarmRuleEngine();

    private AlarmRule rule(String operator, String level, String threshold) {
        AlarmRule rule = new AlarmRule();
        rule.setId(1L);
        rule.setName("高温规则");
        rule.setEnabled(1);
        rule.setOperator(operator);
        rule.setAlarmLevel(level);
        rule.setThreshold(new BigDecimal(threshold));
        return rule;
    }

    private TaskResult numberPoint() {
        TaskResult result = new TaskResult();
        result.setPointName("温度测点");
        result.setValueType("NUMBER");
        result.setUnit("℃");
        return result;
    }

    @Test
    void gtRuleTriggersAboveThreshold() {
        Optional<AlarmEvaluation> hit = engine.evaluate(rule("GT", "CRITICAL", "60"),
                numberPoint(), new BigDecimal("60.1"));
        assertTrue(hit.isPresent());
        assertEquals(AlarmLevel.CRITICAL, hit.get().level());
        assertTrue(hit.get().abnormalReason().contains("60.100℃ > 60"));
        assertTrue(hit.get().abnormalReason().contains("高温规则"));
    }

    @Test
    void gtRuleDoesNotTriggerAtThreshold() {
        assertTrue(engine.evaluate(rule("GT", "WARNING", "60"), numberPoint(), new BigDecimal("60")).isEmpty());
    }

    @Test
    void lteAndEqOperatorsWork() {
        assertTrue(engine.evaluate(rule("LTE", "WARNING", "10"), numberPoint(), new BigDecimal("10")).isPresent());
        assertEquals(AlarmLevel.WARNING,
                engine.evaluate(rule("EQ", "WARNING", "0"), numberPoint(), new BigDecimal("0")).orElseThrow().level());
    }

    @Test
    void disabledOrInvalidRuleIsIgnored() {
        AlarmRule disabled = rule("GT", "WARNING", "60");
        disabled.setEnabled(0);
        assertTrue(engine.evaluate(disabled, numberPoint(), new BigDecimal("90")).isEmpty());
        assertTrue(engine.evaluate(rule("UNKNOWN", "WARNING", "60"), numberPoint(), new BigDecimal("90")).isEmpty());
        assertTrue(engine.evaluate(rule("GT", "UNKNOWN", "60"), numberPoint(), new BigDecimal("90")).isEmpty());
    }

    @Test
    void booleanRuleUsesOperatorOnValue() {
        TaskResult booleanPoint = new TaskResult();
        booleanPoint.setPointName("柜门");
        booleanPoint.setValueType("BOOLEAN");
        Optional<AlarmEvaluation> hit = engine.evaluate(rule("NE", "CRITICAL", "1"),
                booleanPoint, BigDecimal.ZERO);
        assertTrue(hit.isPresent());
        assertEquals(AlarmLevel.CRITICAL, hit.get().level());
        assertTrue(hit.get().abnormalReason().contains("读数 0 != 1"));
    }
}
