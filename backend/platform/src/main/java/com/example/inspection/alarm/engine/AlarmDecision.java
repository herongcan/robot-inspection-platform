package com.example.inspection.alarm.engine;

/**
 * 单条结果行的最终判定：命中的最高级别规则及其规则标识。
 * ruleKey 为 THRESHOLD（点位内置阈值规则）或 RULE:{id}（可配置的告警规则）。
 */
public record AlarmDecision(AlarmEvaluation evaluation, Long ruleId, String ruleKey) {

    public static AlarmDecision normal() {
        return new AlarmDecision(AlarmEvaluation.normal(), null, null);
    }

    public boolean abnormal() {
        return evaluation != null && evaluation.abnormal();
    }
}
