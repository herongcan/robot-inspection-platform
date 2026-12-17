package com.example.inspection.plan;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.inspection.common.BusinessException;
import com.example.inspection.common.PageResult;
import com.example.inspection.plan.dto.PlanRequest;
import com.example.inspection.plan.dto.PlanVO;
import com.example.inspection.plan.entity.InspectionPlan;
import com.example.inspection.plan.mapper.InspectionPlanMapper;
import com.example.inspection.rbac.entity.SysUser;
import com.example.inspection.rbac.mapper.SysUserMapper;
import com.example.inspection.route.entity.InspectionRoute;
import com.example.inspection.route.entity.RoutePoint;
import com.example.inspection.route.mapper.InspectionRouteMapper;
import com.example.inspection.route.mapper.RoutePointMapper;
import com.example.inspection.security.LoginUser;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

@Service
@RequiredArgsConstructor
public class PlanService {

    private final InspectionPlanMapper planMapper;
    private final InspectionRouteMapper routeMapper;
    private final RoutePointMapper routePointMapper;
    private final SysUserMapper userMapper;

    public PageResult<PlanVO> list(long page, long size, String keyword, Boolean enabled) {
        LambdaQueryWrapper<InspectionPlan> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(keyword)) {
            wrapper.like(InspectionPlan::getName, keyword);
        }
        if (enabled != null) {
            wrapper.eq(InspectionPlan::getEnabled, enabled ? 1 : 0);
        }
        wrapper.orderByDesc(InspectionPlan::getCreatedAt);
        Page<InspectionPlan> result = planMapper.selectPage(
                new Page<>(Math.max(1, page), Math.min(100, Math.max(1, size))), wrapper);
        List<PlanVO> list = result.getRecords().stream().map(this::toVO).toList();
        return PageResult.of(list, result.getTotal(), result.getCurrent(), result.getSize());
    }

    public PlanVO get(Long id) {
        return toVO(requirePlan(id));
    }

    @Transactional
    public PlanVO create(PlanRequest request, LoginUser currentUser) {
        InspectionRoute route = validateRoute(request.routeId());
        CronSpec cron = parseCron(request.cron());
        boolean enabled = request.enabled() == null || request.enabled();

        InspectionPlan plan = new InspectionPlan();
        plan.setName(request.name().trim());
        plan.setRouteId(route.getId());
        plan.setCron(cron.expression());
        plan.setEnabled(enabled ? 1 : 0);
        plan.setNextFireAt(enabled ? cron.nextFireAt() : null);
        plan.setCreatedBy(currentUser.getId());
        planMapper.insert(plan);
        return get(plan.getId());
    }

    @Transactional
    public PlanVO update(Long id, PlanRequest request) {
        requirePlan(id);
        InspectionRoute route = validateRoute(request.routeId());
        CronSpec cron = parseCron(request.cron());
        boolean enabled = request.enabled() == null || request.enabled();

        InspectionPlan update = new InspectionPlan();
        update.setId(id);
        update.setName(request.name().trim());
        update.setRouteId(route.getId());
        update.setCron(cron.expression());
        update.setEnabled(enabled ? 1 : 0);
        update.setNextFireAt(enabled ? cron.nextFireAt() : null);
        planMapper.updateById(update);
        return get(id);
    }

    @Transactional
    public void delete(Long id) {
        requirePlan(id);
        planMapper.deleteById(id);
    }

    private InspectionRoute validateRoute(Long routeId) {
        InspectionRoute route = routeMapper.selectById(routeId);
        if (route == null) {
            throw BusinessException.notFound("路线不存在");
        }
        if (route.getEnabled() == null || route.getEnabled() != 1) {
            throw BusinessException.conflict("路线已停用");
        }
        Long pointCount = routePointMapper.selectCount(new LambdaQueryWrapper<RoutePoint>()
                .eq(RoutePoint::getRouteId, routeId));
        if (pointCount == null || pointCount == 0) {
            throw BusinessException.conflict("路线未配置点位");
        }
        return route;
    }

    private CronSpec parseCron(String rawCron) {
        String raw = rawCron.trim();
        String[] fields = raw.split("\\s+");
        if (fields.length == 5) {
            // 兼容 Unix 风格 5 段 cron，自动补上秒位 0。
            raw = "0 " + String.join(" ", fields);
            fields = raw.split("\\s+");
        }
        if (fields.length != 6) {
            throw BusinessException.badRequest("cron 需为 6 位（秒 分 时 日 月 周），如 0 0 9 * * *");
        }
        String expression = String.join(" ", fields);
        try {
            CronExpression parsed = CronExpression.parse(expression);
            LocalDateTime next = parsed.next(LocalDateTime.now());
            if (next == null) {
                throw BusinessException.badRequest("cron 表达式没有下一次触发时间");
            }
            return new CronSpec(expression, next);
        } catch (IllegalArgumentException e) {
            throw BusinessException.badRequest("cron 表达式不合法: " + e.getMessage());
        }
    }

    private InspectionPlan requirePlan(Long id) {
        InspectionPlan plan = planMapper.selectById(id);
        if (plan == null) {
            throw BusinessException.notFound("巡检计划不存在");
        }
        return plan;
    }

    private PlanVO toVO(InspectionPlan plan) {
        PlanVO vo = new PlanVO();
        BeanUtils.copyProperties(plan, vo);
        vo.setEnabled(plan.getEnabled() != null && plan.getEnabled() == 1);
        InspectionRoute route = routeMapper.selectById(plan.getRouteId());
        vo.setRouteName(route == null ? null : route.getName());
        SysUser creator = plan.getCreatedBy() == null ? null : userMapper.selectById(plan.getCreatedBy());
        vo.setCreatedByName(creator == null ? null : creator.getDisplayName());
        return vo;
    }

    private record CronSpec(String expression, LocalDateTime nextFireAt) {
    }
}
