package com.example.inspection.alarm.engine;

import com.example.inspection.alarm.entity.AlarmRule;
import com.example.inspection.common.enums.AlarmLevel;
import com.example.inspection.common.enums.RuleOperator;
import com.example.inspection.common.enums.ValueType;
import com.example.inspection.task.entity.TaskResult;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Optional;

/**
 * 可配置告警规则的纯评估器：单条规则 + 读数 -> 可选评估结果。
 * 生命周期与去重由 AlarmService 处理。
 */
@Component
public class AlarmRuleEngine {

    public Optional<AlarmEvaluation> evaluate(AlarmRule rule, TaskResult snapshot, BigDecimal reading) {
        if (rule == null || snapshot == null || reading == null
                || rule.getEnabled() == null || rule.getEnabled() != 1
                || rule.getThreshold() == null || rule.getOperator() == null || rule.getAlarmLevel() == null) {
            return Optional.empty();
        }
        RuleOperator operator;
        AlarmLevel level;
        try {
            operator = RuleOperator.valueOf(rule.getOperator());
            level = AlarmLevel.valueOf(rule.getAlarmLevel());
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
        if (!operator.matches(reading, rule.getThreshold())) {
            return Optional.empty();
        }
        boolean isBoolean = ValueType.BOOLEAN.name().equals(snapshot.getValueType());
        String readingText = isBoolean
                ? reading.stripTrailingZeros().toPlainString()
                : reading.setScale(3, RoundingMode.HALF_UP).toPlainString();
        String thresholdText = rule.getThreshold().stripTrailingZeros().toPlainString();
        String pointName = snapshot.getPointName() == null ? "点位" : snapshot.getPointName();
        String unit = snapshot.getUnit() == null || snapshot.getUnit().isBlank() ? "" : snapshot.getUnit();
        String reason = "读数 " + readingText + unit + " " + operator.symbol() + " " + thresholdText
                + "（规则：" + rule.getName() + "）";
        String title = pointName + (isBoolean ? " 状态异常" : " 读数异常");
        String description = "读数 " + readingText + unit + " 满足告警规则「" + rule.getName() + "」："
                + operator.symbol() + " " + thresholdText;
        return Optional.of(AlarmEvaluation.abnormal(level, reason, title, description));
    }
}
