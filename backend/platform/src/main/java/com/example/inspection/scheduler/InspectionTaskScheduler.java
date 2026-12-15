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
 * Minimal task scheduling engine (single process, one tick per second):
 * heartbeat timeout / FAULT detection and failing unfinished tasks, then
 * starting due PENDING tasks for ONLINE+enabled robots.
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
            log.error("Scheduler watchdog tick failed", e);
        }
        try {
            startDueTasks();
        } catch (Exception e) {
            log.error("Scheduler dispatch tick failed", e);
        }
        try {
            commandService.failTimedOutCommands();
        } catch (Exception e) {
            log.error("Scheduler command timeout tick failed", e);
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
                    log.info("Robot {} marked OFFLINE (heartbeat timeout)", robot.getCode());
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
            log.info("Task {} failed: {}", task.getTaskNo(), reason);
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
                log.info("Task {} started (robot {})", task.getTaskNo(), robot.getCode());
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
