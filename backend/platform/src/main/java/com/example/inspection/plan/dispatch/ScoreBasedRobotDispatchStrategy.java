package com.example.inspection.plan.dispatch;

import com.example.inspection.common.enums.RobotStatus;
import com.example.inspection.point.entity.InspectionPoint;
import com.example.inspection.robot.entity.Robot;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * 评分 = 0.5 * distanceScore + 0.3 * batteryScore + 0.2 * loadScore。
 *
 * <p>准入条件：已启用 + ONLINE + 无执行中任务 + 电量 >= minBattery。
 * distanceScore 按机器人到路线第一个点位的距离计算（0-100 示意坐标系，用最大对角线归一化）。
 * loadScore 恒为 1.0，因为忙碌机器人已被服务和策略过滤掉；保留该维度是为后续
 * 能力感知策略预留。</p>
 */
@Component
public class ScoreBasedRobotDispatchStrategy implements RobotDispatchStrategy {

    private static final double MAX_DISTANCE = Math.sqrt(100.0 * 100.0 * 2.0);

    @Override
    public String name() {
        return "score-based";
    }

    @Override
    public Optional<RobotDispatchDecision> select(RobotDispatchContext context) {
        Robot bestRobot = null;
        double bestScore = -1;
        double bestDistance = 0;
        int bestBattery = 0;
        double bestDistanceScore = 0;
        double bestBatteryScore = 0;

        for (Robot robot : context.robots()) {
            if (robot.getEnabled() == null || robot.getEnabled() != 1) {
                continue;
            }
            if (!RobotStatus.ONLINE.name().equals(robot.getStatus())) {
                continue;
            }
            if (context.busyRobotIds().contains(robot.getId())) {
                continue;
            }
            int battery = robot.getBattery() == null ? 0 : Math.max(0, Math.min(100, robot.getBattery()));
            if (battery < context.minBattery()) {
                continue;
            }
            double distance = distance(robot, context.firstPoint());
            double distanceScore = Math.max(0.0, 1.0 - distance / MAX_DISTANCE);
            double batteryScore = battery / 100.0;
            double loadScore = 1.0;
            double score = 0.5 * distanceScore + 0.3 * batteryScore + 0.2 * loadScore;

            boolean better = score > bestScore + 1e-9
                    || (Math.abs(score - bestScore) <= 1e-9
                    && (bestRobot == null || battery > bestBattery
                    || (battery == bestBattery && robot.getId() < bestRobot.getId())));
            if (better) {
                bestRobot = robot;
                bestScore = score;
                bestDistance = distance;
                bestBattery = battery;
                bestDistanceScore = distanceScore;
                bestBatteryScore = batteryScore;
            }
        }

        if (bestRobot == null) {
            return Optional.empty();
        }
        return Optional.of(new RobotDispatchDecision(bestRobot, bestScore, bestDistance, bestBattery,
                bestDistanceScore, bestBatteryScore, 1.0));
    }

    private double distance(Robot robot, InspectionPoint point) {
        if (robot.getPositionX() == null || robot.getPositionY() == null
                || point == null || point.getPositionX() == null || point.getPositionY() == null) {
            return MAX_DISTANCE / 2;
        }
        double dx = robot.getPositionX().doubleValue() - point.getPositionX().doubleValue();
        double dy = robot.getPositionY().doubleValue() - point.getPositionY().doubleValue();
        return Math.hypot(dx, dy);
    }
}
