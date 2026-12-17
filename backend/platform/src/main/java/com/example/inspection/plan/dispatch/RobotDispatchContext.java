package com.example.inspection.plan.dispatch;

import com.example.inspection.point.entity.InspectionPoint;
import com.example.inspection.robot.entity.Robot;
import com.example.inspection.route.entity.InspectionRoute;

import java.util.List;
import java.util.Set;

public record RobotDispatchContext(
        InspectionRoute route,
        InspectionPoint firstPoint,
        List<Robot> robots,
        Set<Long> busyRobotIds,
        int minBattery
) {
}
