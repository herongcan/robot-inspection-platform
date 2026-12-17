package com.example.inspection.plan.dispatch;

import com.example.inspection.common.enums.RobotStatus;
import com.example.inspection.point.entity.InspectionPoint;
import com.example.inspection.robot.entity.Robot;
import com.example.inspection.route.entity.InspectionRoute;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ScoreBasedRobotDispatchStrategyTest {

    private final ScoreBasedRobotDispatchStrategy strategy = new ScoreBasedRobotDispatchStrategy();

    private Robot robot(long id, String code, double x, double y, int battery, String status) {
        Robot robot = new Robot();
        robot.setId(id);
        robot.setCode(code);
        robot.setEnabled(1);
        robot.setStatus(status);
        robot.setBattery(battery);
        robot.setPositionX(BigDecimal.valueOf(x));
        robot.setPositionY(BigDecimal.valueOf(y));
        return robot;
    }

    private RobotDispatchContext context(List<Robot> robots, Set<Long> busy, int minBattery) {
        InspectionPoint firstPoint = new InspectionPoint();
        firstPoint.setPositionX(BigDecimal.ZERO);
        firstPoint.setPositionY(BigDecimal.ZERO);
        InspectionRoute route = new InspectionRoute();
        route.setId(1L);
        return new RobotDispatchContext(route, firstPoint, robots, busy, minBattery);
    }

    @Test
    void selectsClosestEligibleRobotByScore() {
        Robot far = robot(1, "FAR", 80, 80, 100, RobotStatus.ONLINE.name());
        Robot near = robot(2, "NEAR", 5, 5, 90, RobotStatus.ONLINE.name());
        Optional<RobotDispatchDecision> decision = strategy.select(context(List.of(far, near), Set.of(), 30));
        assertTrue(decision.isPresent());
        assertEquals("NEAR", decision.get().robot().getCode());
        assertEquals(0.5 * decision.get().distanceScore() + 0.3 * 0.9 + 0.2, decision.get().score(), 1e-9);
    }

    @Test
    void filtersOfflineBusyDisabledAndLowBatteryRobots() {
        Robot offline = robot(1, "OFFLINE", 0, 0, 100, RobotStatus.OFFLINE.name());
        Robot busy = robot(2, "BUSY", 0, 0, 100, RobotStatus.ONLINE.name());
        Robot lowBattery = robot(3, "LOW", 0, 0, 10, RobotStatus.ONLINE.name());
        Robot disabled = robot(4, "DISABLED", 0, 0, 100, RobotStatus.ONLINE.name());
        disabled.setEnabled(0);
        Robot eligible = robot(5, "OK", 10, 10, 80, RobotStatus.ONLINE.name());

        Optional<RobotDispatchDecision> decision = strategy.select(
                context(List.of(offline, busy, lowBattery, disabled, eligible), Set.of(2L), 30));
        assertTrue(decision.isPresent());
        assertEquals("OK", decision.get().robot().getCode());
    }

    @Test
    void returnsEmptyWhenNoRobotIsEligible() {
        Robot busy = robot(1, "BUSY", 0, 0, 100, RobotStatus.ONLINE.name());
        assertTrue(strategy.select(context(List.of(busy), Set.of(1L), 30)).isEmpty());
    }
}
