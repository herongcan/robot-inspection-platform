package com.example.inspection.alarm;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.inspection.alarm.dto.AlarmRuleRequest;
import com.example.inspection.alarm.dto.AlarmRuleVO;
import com.example.inspection.alarm.entity.AlarmRule;
import com.example.inspection.alarm.mapper.AlarmRuleMapper;
import com.example.inspection.common.BusinessException;
import com.example.inspection.common.PageResult;
import com.example.inspection.common.enums.AlarmLevel;
import com.example.inspection.common.enums.RuleOperator;
import com.example.inspection.common.enums.ValueType;
import com.example.inspection.point.entity.InspectionPoint;
import com.example.inspection.point.mapper.InspectionPointMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.util.List;

@Service
@RequiredArgsConstructor
public class AlarmRuleService {

    private static final BigDecimal MAX_THRESHOLD = new BigDecimal("99999999999.999");

    private final AlarmRuleMapper ruleMapper;
    private final InspectionPointMapper pointMapper;

    public PageResult<AlarmRuleVO> list(long page, long size, Long pointId, Boolean enabled, String keyword) {
        LambdaQueryWrapper<AlarmRule> wrapper = new LambdaQueryWrapper<>();
        if (pointId != null) {
            wrapper.eq(AlarmRule::getPointId, pointId);
        }
        if (enabled != null) {
            wrapper.eq(AlarmRule::getEnabled, enabled ? 1 : 0);
        }
        if (StringUtils.hasText(keyword)) {
            wrapper.like(AlarmRule::getName, keyword.trim());
        }
        wrapper.orderByDesc(AlarmRule::getId);
        Page<AlarmRule> result = ruleMapper.selectPage(
                new Page<>(Math.max(1, page), Math.min(100, Math.max(1, size))), wrapper);
        List<AlarmRuleVO> list = result.getRecords().stream().map(this::toVO).toList();
        return PageResult.of(list, result.getTotal(), result.getCurrent(), result.getSize());
    }

    public AlarmRuleVO get(Long id) {
        return toVO(requireRule(id));
    }

    @Transactional
    public AlarmRuleVO create(AlarmRuleRequest request) {
        Validated validated = validate(request);
        AlarmRule rule = new AlarmRule();
        rule.setName(request.name().trim());
        rule.setPointId(validated.point().getId());
        rule.setOperator(validated.operator().name());
        rule.setThreshold(validated.threshold());
        rule.setAlarmLevel(validated.level().name());
        rule.setEnabled(request.enabled() == null || request.enabled() ? 1 : 0);
        rule.setRemark(request.remark());
        ruleMapper.insert(rule);
        return get(rule.getId());
    }

    @Transactional
    public AlarmRuleVO update(Long id, AlarmRuleRequest request) {
        requireRule(id);
        Validated validated = validate(request);
        AlarmRule update = new AlarmRule();
        update.setId(id);
        update.setName(request.name().trim());
        update.setPointId(validated.point().getId());
        update.setOperator(validated.operator().name());
        update.setThreshold(validated.threshold());
        update.setAlarmLevel(validated.level().name());
        update.setEnabled(request.enabled() == null || request.enabled() ? 1 : 0);
        update.setRemark(request.remark());
        ruleMapper.updateById(update);
        return get(id);
    }

    @Transactional
    public void delete(Long id) {
        requireRule(id);
        ruleMapper.deleteById(id);
    }

    private Validated validate(AlarmRuleRequest request) {
        InspectionPoint point = pointMapper.selectById(request.pointId());
        if (point == null) {
            throw BusinessException.notFound("点位不存在");
        }
        RuleOperator operator;
        AlarmLevel level;
        try {
            operator = RuleOperator.valueOf(request.operator().trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw BusinessException.badRequest("操作符仅支持 GT/GTE/LT/LTE/EQ/NE");
        }
        try {
            level = AlarmLevel.valueOf(request.alarmLevel().trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw BusinessException.badRequest("告警级别仅支持 WARNING / CRITICAL");
        }
        BigDecimal threshold = request.threshold();
        if (ValueType.BOOLEAN.name().equals(point.getValueType())) {
            if (operator != RuleOperator.EQ && operator != RuleOperator.NE) {
                throw BusinessException.badRequest("开关量规则仅支持 EQ / NE 操作符");
            }
            if (threshold.compareTo(BigDecimal.ZERO) != 0 && threshold.compareTo(BigDecimal.ONE) != 0) {
                throw BusinessException.badRequest("开关量规则阈值只能为 0 或 1");
            }
        } else {
            if (threshold.stripTrailingZeros().scale() > 3) {
                throw BusinessException.badRequest("阈值最多保留 3 位小数");
            }
            if (threshold.abs().compareTo(MAX_THRESHOLD) > 0) {
                throw BusinessException.badRequest("阈值超出允许范围");
            }
        }
        return new Validated(point, operator, level, threshold);
    }

    private AlarmRule requireRule(Long id) {
        AlarmRule rule = ruleMapper.selectById(id);
        if (rule == null) {
            throw BusinessException.notFound("告警规则不存在");
        }
        return rule;
    }

    private AlarmRuleVO toVO(AlarmRule rule) {
        AlarmRuleVO vo = new AlarmRuleVO();
        BeanUtils.copyProperties(rule, vo);
        vo.setEnabled(rule.getEnabled() != null && rule.getEnabled() == 1);
        InspectionPoint point = rule.getPointId() == null ? null : pointMapper.selectById(rule.getPointId());
        if (point != null) {
            vo.setPointName(point.getName());
            vo.setValueType(point.getValueType());
            vo.setUnit(point.getUnit());
        }
        return vo;
    }

    private record Validated(InspectionPoint point, RuleOperator operator, AlarmLevel level, BigDecimal threshold) {
    }
}
