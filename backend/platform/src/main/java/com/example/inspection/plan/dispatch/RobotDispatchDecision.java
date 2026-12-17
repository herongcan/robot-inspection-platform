package com.example.inspection.plan.dispatch;

import com.example.inspection.robot.entity.Robot;

public record RobotDispatchDecision(
        Robot robot,
        double score,
        double distance,
        int battery,
        double distanceScore,
        double batteryScore,
        double loadScore
) {
}
