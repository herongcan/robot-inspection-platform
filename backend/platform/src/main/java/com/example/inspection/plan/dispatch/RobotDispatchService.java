package com.example.inspection.plan.dispatch;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.inspection.point.entity.InspectionPoint;
import com.example.inspection.point.mapper.InspectionPointMapper;
import com.example.inspection.robot.entity.Robot;
import com.example.inspection.robot.mapper.RobotMapper;
import com.example.inspection.route.entity.InspectionRoute;
import com.example.inspection.route.entity.RoutePoint;
import com.example.inspection.route.mapper.RoutePointMapper;
import com.example.inspection.task.entity.InspectionTask;
import com.example.inspection.task.mapper.InspectionTaskMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class RobotDispatchService {

    private final RobotMapper robotMapper;
    private final InspectionTaskMapper taskMapper;
    private final RoutePointMapper routePointMapper;
    private final InspectionPointMapper pointMapper;
    private final RobotDispatchStrategy strategy;

    @Value("${app.scheduler.dispatch-min-battery:30}")
    private int minBattery;

    public Optional<RobotDispatchDecision> selectBestRobot(InspectionRoute route) {
        List<RoutePoint> routePoints = routePointMapper.selectList(new LambdaQueryWrapper<RoutePoint>()
                .eq(RoutePoint::getRouteId, route.getId())
                .orderByAsc(RoutePoint::getSeq));
        if (routePoints.isEmpty()) {
            return Optional.empty();
        }
        InspectionPoint firstPoint = pointMapper.selectById(routePoints.get(0).getPointId());
        List<Robot> robots = robotMapper.selectList(new LambdaQueryWrapper<Robot>()
                .eq(Robot::getEnabled, 1));
        List<InspectionTask> activeTasks = taskMapper.selectList(new LambdaQueryWrapper<InspectionTask>()
                .in(InspectionTask::getStatus, com.example.inspection.common.enums.TaskStatus.PENDING.name(),
                        com.example.inspection.common.enums.TaskStatus.RUNNING.name()));
        Set<Long> busyRobotIds = activeTasks.stream()
                .map(InspectionTask::getRobotId)
                .collect(Collectors.toSet());
        RobotDispatchContext context = new RobotDispatchContext(route, firstPoint, robots,
                busyRobotIds == null ? Collections.emptySet() : busyRobotIds, minBattery);
        return strategy.select(context);
    }
}
