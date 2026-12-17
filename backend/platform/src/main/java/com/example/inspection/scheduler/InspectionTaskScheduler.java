package com.example.inspection.scheduler;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.example.inspection.common.enums.RobotStatus;
import com.example.inspection.common.enums.ScheduleType;
import com.example.inspection.common.enums.TaskStatus;
import com.example.inspection.commands.CommandService;
import com.example.inspection.robot.entity.Robot;
import com.example.inspection.robot.mapper.RobotMapper;
import com.example.inspection.task.TaskStateService;
import com.example.inspection.task.entity.InspectionTask;
import com.example.inspection.task.mapper.InspectionTaskMapper;
import org.springframework.data.redis.core.StringRedisTemplate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 最小化任务调度引擎（单进程，每秒一次 tick）：
 * 先做心跳超时/故障检测并终止未完成任务，再为 ONLINE 且已启用的机器人启动到期的 PENDING 任务。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class InspectionTaskScheduler {

    private final InspectionTaskMapper taskMapper;
    private final RobotMapper robotMapper;
    private final TaskStateService taskStateService;
    private final CommandService commandService;
    private final StringRedisTemplate redisTemplate;

    @Value("${app.scheduler.offline-timeout-seconds:15}")
    private long offlineTimeoutSeconds;

    @Scheduled(fixedDelayString = "${app.scheduler.tick-ms:1000}")
    public void tick() {
        try {
            detectOfflineAndFault();
        } catch (Exception e) {
            log.error("调度器看门狗轮询执行失败", e);
        }
        try {
            startDueTasks();
        } catch (Exception e) {
            log.error("调度器派发轮询执行失败", e);
        }
        try {
            commandService.failTimedOutCommands();
        } catch (Exception e) {
            log.error("调度器指令超时检查执行失败", e);
        }
    }

    private void detectOfflineAndFault() {
        LocalDateTime threshold = LocalDateTime.now().minusSeconds(offlineTimeoutSeconds);
        List<Robot> robots = robotMapper.selectList(new LambdaQueryWrapper<Robot>()
                .eq(Robot::getEnabled, 1)
                .ne(Robot::getStatus, RobotStatus.OFFLINE.name()));
        for (Robot robot : robots) {
            boolean onlineKeyPresent = hasOnlineKey(robot.getId());
            boolean stale = !onlineKeyPresent && (robot.getLastHeartbeatAt() == null
                    || robot.getLastHeartbeatAt().isBefore(threshold));
            if (stale) {
                int updated = robotMapper.update(null, new LambdaUpdateWrapper<Robot>()
                        .eq(Robot::getId, robot.getId())
                        .eq(Robot::getEnabled, 1)
                        .ne(Robot::getStatus, RobotStatus.OFFLINE.name())
                        .set(Robot::getStatus, RobotStatus.OFFLINE.name()));
                if (updated > 0) {
                    failRunningTasks(robot.getId(), "机器人心跳超时");
                    log.info("机器人 {} 标记为离线（心跳超时）", robot.getCode());
                }
                continue;
            }
            if (RobotStatus.FAULT.name().equals(robot.getStatus())) {
                failRunningTasks(robot.getId(), "机器人故障");
            }
        }
    }

    private void failRunningTasks(Long robotId, String reason) {
        List<InspectionTask> running = taskMapper.selectList(new LambdaQueryWrapper<InspectionTask>()
                .eq(InspectionTask::getRobotId, robotId)
                .eq(InspectionTask::getStatus, TaskStatus.RUNNING.name()));
        for (InspectionTask task : running) {
            taskStateService.failTask(task.getId(), reason);
            log.info("任务 {} 执行失败：{}", task.getTaskNo(), reason);
        }
    }

    private void startDueTasks() {
        LocalDateTime now = LocalDateTime.now();
        List<InspectionTask> candidates = taskMapper.selectList(new LambdaQueryWrapper<InspectionTask>()
                .eq(InspectionTask::getStatus, TaskStatus.PENDING.name())
                .and(w -> w.eq(InspectionTask::getScheduleType, ScheduleType.IMMEDIATE.name())
                        .or(q -> q.eq(InspectionTask::getScheduleType, ScheduleType.SCHEDULED.name())
                                .le(InspectionTask::getScheduledAt, now)))
                .orderByAsc(InspectionTask::getId));
        for (InspectionTask task : candidates) {
            Robot robot = robotMapper.selectById(task.getRobotId());
            if (robot == null || robot.getEnabled() == null || robot.getEnabled() != 1
                    || !RobotStatus.ONLINE.name().equals(robot.getStatus())) {
                continue;
            }
            Long running = taskMapper.selectCount(new LambdaQueryWrapper<InspectionTask>()
                    .eq(InspectionTask::getRobotId, task.getRobotId())
                    .eq(InspectionTask::getStatus, TaskStatus.RUNNING.name()));
            if (running != null && running > 0) {
                continue;
            }
            if (taskStateService.startTask(task.getId())) {
                log.info("任务 {} 已启动（机器人 {}）", task.getTaskNo(), robot.getCode());
            }
        }
    }

    private boolean hasOnlineKey(Long robotId) {
        try {
            return Boolean.TRUE.equals(redisTemplate.hasKey("robot:online:" + robotId));
        } catch (Exception e) {
            return false;
        }
    }
}
