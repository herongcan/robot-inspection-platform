package com.example.inspection.plan.dispatch;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.example.inspection.common.BusinessException;
import com.example.inspection.plan.entity.InspectionPlan;
import com.example.inspection.plan.mapper.InspectionPlanMapper;
import com.example.inspection.robot.entity.Robot;
import com.example.inspection.route.entity.InspectionRoute;
import com.example.inspection.route.mapper.InspectionRouteMapper;
import com.example.inspection.security.LoginUser;
import com.example.inspection.task.TaskService;
import com.example.inspection.task.dto.TaskDetailVO;
import com.example.inspection.task.entity.InspectionTask;
import com.example.inspection.task.mapper.InspectionTaskMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;

/**
 * 触发到期的巡检计划。计划与任务分离建模：计划是 cron 模板，每次触发都按配置的
 * 机器人调度策略尝试创建一个任务。唯一的 trigger_key 保证重试/多实例下的生成幂等。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PlanDispatchService {

    private static final DateTimeFormatter TRIGGER_TIME = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final InspectionPlanMapper planMapper;
    private final InspectionTaskMapper taskMapper;
    private final InspectionRouteMapper routeMapper;
    private final RobotDispatchService robotDispatchService;
    private final TaskService taskService;

    public void fireDuePlans() {
        LocalDateTime now = LocalDateTime.now();
        List<InspectionPlan> due = planMapper.selectList(new LambdaQueryWrapper<InspectionPlan>()
                .eq(InspectionPlan::getEnabled, 1)
                .isNotNull(InspectionPlan::getNextFireAt)
                .le(InspectionPlan::getNextFireAt, now)
                .orderByAsc(InspectionPlan::getNextFireAt)
                .last("LIMIT 50"));
        for (InspectionPlan plan : due) {
            try {
                firePlan(plan, now);
            } catch (Exception e) {
                log.error("巡检计划 {} 触发失败", plan.getId(), e);
            }
        }
    }

    private void firePlan(InspectionPlan plan, LocalDateTime now) {
        LocalDateTime fireAt = plan.getNextFireAt();
        String triggerKey = "plan:" + plan.getId() + ":" + fireAt.format(TRIGGER_TIME);
        String result;

        InspectionTask existing = taskMapper.selectOne(new LambdaQueryWrapper<InspectionTask>()
                .eq(InspectionTask::getTriggerKey, triggerKey));
        if (existing != null) {
            result = "幂等跳过：任务 " + existing.getTaskNo() + " 已生成";
        } else {
            InspectionRoute route = routeMapper.selectById(plan.getRouteId());
            if (route == null || route.getEnabled() == null || route.getEnabled() != 1) {
                result = "跳过：路线不存在或已停用";
            } else {
                Optional<RobotDispatchDecision> decision = robotDispatchService.selectBestRobot(route);
                if (decision.isEmpty()) {
                    result = "跳过：无可用机器人（需在线、空闲、电量充足）";
                } else {
                    RobotDispatchDecision d = decision.get();
                    Robot robot = d.robot();
                    try {
                        TaskDetailVO task = taskService.createFromPlan(plan.getId(), robot.getId(),
                                route.getId(), plan.getName(), plan.getCreatedBy(), triggerKey);
                        result = "已生成任务 " + task.getTaskNo() + "，机器人 " + robot.getCode()
                                + "，评分 " + String.format("%.3f", d.score());
                    } catch (DataIntegrityViolationException e) {
                        result = "幂等跳过：触发记录已存在";
                    } catch (BusinessException e) {
                        result = "跳过：" + e.getMessage();
                    }
                }
            }
        }
        advance(plan, fireAt, now, result);
    }

    private void advance(InspectionPlan plan, LocalDateTime fireAt, LocalDateTime now, String result) {
        LocalDateTime next;
        try {
            next = CronExpression.parse(plan.getCron()).next(now);
        } catch (Exception e) {
            next = null;
        }
        LambdaUpdateWrapper<InspectionPlan> update = new LambdaUpdateWrapper<InspectionPlan>()
                .eq(InspectionPlan::getId, plan.getId())
                .eq(InspectionPlan::getNextFireAt, fireAt)
                .set(InspectionPlan::getNextFireAt, next)
                .set(InspectionPlan::getLastFiredAt, now)
                .set(InspectionPlan::getLastResult, truncate(result, 255));
        if (next == null) {
            update.set(InspectionPlan::getEnabled, 0);
        }
        int updated = planMapper.update(null, update);
        if (updated > 0) {
            log.info("巡检计划 {} 已触发，触发时间 {} -> 下次={}，结果={}", plan.getId(), fireAt, next, result);
        }
    }

    /**
     * 手动触发（也用于演示调度策略，无需等待 cron）。
     */
    public TaskDetailVO runNow(Long planId, LoginUser user) {
        InspectionPlan plan = planMapper.selectById(planId);
        if (plan == null) {
            throw BusinessException.notFound("巡检计划不存在");
        }
        InspectionRoute route = routeMapper.selectById(plan.getRouteId());
        if (route == null || route.getEnabled() == null || route.getEnabled() != 1) {
            throw BusinessException.conflict("路线不存在或已停用");
        }
        RobotDispatchDecision decision = robotDispatchService.selectBestRobot(route)
                .orElseThrow(() -> BusinessException.conflict("当前无可用机器人（需在线、空闲且电量充足）"));
        TaskDetailVO task = taskService.createFromPlan(plan.getId(), decision.robot().getId(),
                route.getId(), plan.getName(), user.getId(), null);
        planMapper.update(null, new LambdaUpdateWrapper<InspectionPlan>()
                .eq(InspectionPlan::getId, planId)
                .set(InspectionPlan::getLastFiredAt, LocalDateTime.now())
                .set(InspectionPlan::getLastResult, "手动触发：任务 " + task.getTaskNo()));
        return task;
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }
}
