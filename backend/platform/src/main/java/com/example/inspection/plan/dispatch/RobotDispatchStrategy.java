package com.example.inspection.plan.dispatch;

import java.util.Optional;

/**
 * 计划生成任务时的机器人选择策略。各实现可互换（当前按评分选择；后续可扩展为能力/区域感知）。
 */
public interface RobotDispatchStrategy {

    String name();

    Optional<RobotDispatchDecision> select(RobotDispatchContext context);
}
