package com.example.inspection.alarm.engine;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.inspection.alarm.entity.AlarmRule;
import com.example.inspection.alarm.mapper.AlarmRuleMapper;
import com.example.inspection.common.enums.AlarmLevel;
import com.example.inspection.task.entity.TaskResult;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

/**
 * 合并点位快照的内置阈值规则与可配置的 alarm_rule 记录，返回命中的最高级别结果。
 */
@Service
@RequiredArgsConstructor
public class AlarmEvaluationService {

    private final AlarmEngine alarmEngine;
    private final AlarmRuleEngine alarmRuleEngine;
    private final AlarmRuleMapper alarmRuleMapper;

    public AlarmDecision evaluate(TaskResult snapshot, BigDecimal reading) {
        AlarmDecision best = null;
        AlarmEvaluation base = alarmEngine.evaluate(snapshot, reading);
        if (base.abnormal()) {
            best = new AlarmDecision(base, null, "THRESHOLD");
        }
        if (snapshot != null && snapshot.getPointId() != null) {
            List<AlarmRule> rules = alarmRuleMapper.selectList(new LambdaQueryWrapper<AlarmRule>()
                    .eq(AlarmRule::getPointId, snapshot.getPointId())
                    .eq(AlarmRule::getEnabled, 1)
                    .orderByAsc(AlarmRule::getId));
            for (AlarmRule rule : rules) {
                Optional<AlarmEvaluation> ruleHit = alarmRuleEngine.evaluate(rule, snapshot, reading);
                if (ruleHit.isEmpty()) {
                    continue;
                }
                AlarmEvaluation evaluation = ruleHit.get();
                if (best == null || severity(evaluation.level()) > severity(best.evaluation().level())) {
                    best = new AlarmDecision(evaluation, rule.getId(), "RULE:" + rule.getId());
                }
            }
        }
        return best == null ? AlarmDecision.normal() : best;
    }

    private int severity(AlarmLevel level) {
        if (level == AlarmLevel.CRITICAL) {
            return 2;
        }
        if (level == AlarmLevel.WARNING) {
            return 1;
        }
        return 0;
    }
}
