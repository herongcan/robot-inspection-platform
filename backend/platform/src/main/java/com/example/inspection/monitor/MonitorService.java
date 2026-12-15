package com.example.inspection.monitor;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.inspection.common.enums.ResultStatus;
import com.example.inspection.common.enums.RobotStatus;
import com.example.inspection.common.enums.TaskStatus;
import com.example.inspection.monitor.dto.MonitorOverviewVO;
import com.example.inspection.robot.entity.Robot;
import com.example.inspection.robot.mapper.RobotMapper;
import com.example.inspection.route.entity.InspectionRoute;
import com.example.inspection.route.mapper.InspectionRouteMapper;
import com.example.inspection.task.entity.InspectionTask;
import com.example.inspection.task.entity.TaskResult;
import com.example.inspection.task.mapper.InspectionTaskMapper;
import com.example.inspection.task.mapper.TaskResultMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class MonitorService {

    private final RobotMapper robotMapper;
    private final InspectionTaskMapper taskMapper;
    private final TaskResultMapper resultMapper;
    private final InspectionRouteMapper routeMapper;

    public MonitorOverviewVO overview() {
        List<Robot> robots = robotMapper.selectList(new LambdaQueryWrapper<Robot>()
                .orderByDesc(Robot::getEnabled).orderByAsc(Robot::getCode));
        List<InspectionTask> tasks = taskMapper.selectList(new LambdaQueryWrapper<InspectionTask>()
                .orderByAsc(InspectionTask::getId));
        List<InspectionTask> running = tasks.stream()
                .filter(t -> TaskStatus.RUNNING.name().equals(t.getStatus())).toList();
        List<InspectionTask> pending = tasks.stream()
                .filter(t -> TaskStatus.PENDING.name().equals(t.getStatus())).toList();

        Map<Long, Long> activeTaskByRobot = new HashMap<>();
        for (InspectionTask task : tasks) {
            if (TaskStatus.PENDING.name().equals(task.getStatus())
                    || TaskStatus.RUNNING.name().equals(task.getStatus())) {
                activeTaskByRobot.putIfAbsent(task.getRobotId(), task.getId());
            }
        }
        Map<Long, String> currentPoints = new HashMap<>();
        if (!running.isEmpty()) {
            List<Long> runningIds = running.stream().map(InspectionTask::getId).toList();
            resultMapper.selectList(new LambdaQueryWrapper<TaskResult>()
                            .in(TaskResult::getTaskId, runningIds)
                            .eq(TaskResult::getStatus, ResultStatus.RUNNING.name())
                            .orderByAsc(TaskResult::getSeq))
                    .forEach(result -> currentPoints.putIfAbsent(result.getTaskId(), result.getPointName()));
        }
        Map<Long, String> robotNames = robots.stream()
                .collect(Collectors.toMap(Robot::getId, Robot::getName, (a, b) -> a));
        Map<Long, String> routeNames = routeMapper.selectList(new LambdaQueryWrapper<InspectionRoute>()).stream()
                .collect(Collectors.toMap(InspectionRoute::getId, InspectionRoute::getName, (a, b) -> a));

        long enabledTotal = robots.stream().filter(r -> r.getEnabled() != null && r.getEnabled() == 1).count();
        long enabledOnline = robots.stream().filter(r -> r.getEnabled() != null && r.getEnabled() == 1
                && RobotStatus.ONLINE.name().equals(r.getStatus())).count();
        MonitorOverviewVO.Counts counts = new MonitorOverviewVO.Counts(enabledTotal, enabledOnline,
                running.size(), pending.size());
        List<MonitorOverviewVO.RobotItem> robotItems = robots.stream()
                .map(robot -> new MonitorOverviewVO.RobotItem(robot.getId(), robot.getCode(), robot.getName(),
                        robot.getEnabled() != null && robot.getEnabled() == 1, robot.getStatus(), robot.getBattery(),
                        robot.getPositionX(), robot.getPositionY(), robot.getLastHeartbeatAt(),
                        activeTaskByRobot.get(robot.getId())))
                .toList();
        List<MonitorOverviewVO.TaskItem> runningItems = running.stream()
                .map(task -> toTaskItem(task, robotNames, routeNames, currentPoints)).toList();
        List<MonitorOverviewVO.TaskItem> pendingItems = pending.stream()
                .map(task -> toTaskItem(task, robotNames, routeNames, currentPoints)).toList();
        return new MonitorOverviewVO(counts, robotItems, runningItems, pendingItems);
    }

    private MonitorOverviewVO.TaskItem toTaskItem(InspectionTask task, Map<Long, String> robotNames,
                                                  Map<Long, String> routeNames, Map<Long, String> currentPoints) {
        return new MonitorOverviewVO.TaskItem(task.getId(), task.getTaskNo(), task.getName(), task.getRobotId(),
                robotNames.get(task.getRobotId()), task.getRouteId(), routeNames.get(task.getRouteId()),
                task.getScheduleType(), task.getScheduledAt(), task.getStatus(), task.getTotalPoints(),
                task.getCompletedPoints(), currentPoints.get(task.getId()), task.getStartedAt());
    }
}
