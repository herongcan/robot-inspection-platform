package com.example.inspection.pipeline;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.example.inspection.alarm.AlarmService;
import com.example.inspection.alarm.engine.AlarmEngine;
import com.example.inspection.alarm.engine.AlarmEvaluation;
import com.example.inspection.common.BusinessException;
import com.example.inspection.common.enums.ResultStatus;
import com.example.inspection.common.enums.TaskStatus;
import com.example.inspection.events.EventPublisher;
import com.example.inspection.pipeline.dto.ResultReportResponse;
import com.example.inspection.robot.entity.Robot;
import com.example.inspection.task.entity.InspectionTask;
import com.example.inspection.task.entity.TaskResult;
import com.example.inspection.task.mapper.InspectionTaskMapper;
import com.example.inspection.task.mapper.TaskResultMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Real-time result processing pipeline: validate -> alarm engine -> persist
 * result/alarm -> advance the next point or complete the task, all in one
 * database transaction. Idempotent on (taskId, seq) already-DONE reports.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ResultReportService {

    private static final BigDecimal MAX_READING = new BigDecimal("999999999.999");

    private final InspectionTaskMapper taskMapper;
    private final TaskResultMapper resultMapper;
    private final AlarmEngine alarmEngine;
    private final AlarmService alarmService;
    private final EventPublisher eventPublisher;

    @Transactional
    public ResultReportResponse process(Robot robot, Long taskId, Long seq, BigDecimal readingValue) {
        InspectionTask task = taskMapper.selectById(taskId);
        if (task == null || !task.getRobotId().equals(robot.getId())) {
            throw BusinessException.notFound("任务不存在");
        }
        if (!TaskStatus.RUNNING.name().equals(task.getStatus())) {
            throw BusinessException.conflict("任务当前状态不可上报结果");
        }
        TaskResult result = resultMapper.selectOne(new LambdaQueryWrapper<TaskResult>()
                .eq(TaskResult::getTaskId, taskId).eq(TaskResult::getSeq, seq));
        if (result == null) {
            throw BusinessException.notFound("任务点位不存在");
        }
        if (ResultStatus.DONE.name().equals(result.getStatus())) {
            return idempotentResponse(task, result);
        }
        if (!ResultStatus.RUNNING.name().equals(result.getStatus())) {
            throw BusinessException.conflict("点位顺序不匹配");
        }
        validateReading(result, readingValue);

        LocalDateTime now = LocalDateTime.now();
        AlarmEvaluation evaluation = alarmEngine.evaluate(result, readingValue);
        int updated = resultMapper.update(null, new LambdaUpdateWrapper<TaskResult>()
                .eq(TaskResult::getId, result.getId())
                .eq(TaskResult::getStatus, ResultStatus.RUNNING.name())
                .set(TaskResult::getStatus, ResultStatus.DONE.name())
                .set(TaskResult::getReadingValue, readingValue)
                .set(TaskResult::getIsAbnormal, evaluation.abnormal() ? 1 : 0)
                .set(TaskResult::getAbnormalReason, evaluation.abnormal() ? evaluation.abnormalReason() : null)
                .set(TaskResult::getExecutedAt, now)
                .set(TaskResult::getUpdatedAt, now));
        if (updated == 0) {
            TaskResult latest = resultMapper.selectById(result.getId());
            if (latest != null && ResultStatus.DONE.name().equals(latest.getStatus())) {
                return idempotentResponse(task, latest);
            }
            throw BusinessException.conflict("点位顺序不匹配");
        }

        TaskResult next = resultMapper.selectList(new LambdaQueryWrapper<TaskResult>()
                        .eq(TaskResult::getTaskId, taskId)
                        .eq(TaskResult::getStatus, ResultStatus.PENDING.name())
                        .orderByAsc(TaskResult::getSeq).last("LIMIT 1"))
                .stream().findFirst().orElse(null);
        if (next != null) {
            resultMapper.update(null, new LambdaUpdateWrapper<TaskResult>()
                    .eq(TaskResult::getId, next.getId())
                    .eq(TaskResult::getStatus, ResultStatus.PENDING.name())
                    .set(TaskResult::getStatus, ResultStatus.RUNNING.name())
                    .set(TaskResult::getUpdatedAt, now));
        }

        int completedPoints = (task.getCompletedPoints() == null ? 0 : task.getCompletedPoints()) + 1;
        int alarmCount = task.getAlarmCount() == null ? 0 : task.getAlarmCount();
        if (evaluation.abnormal()) {
            alarmService.createForResult(task, robot.getId(), result, readingValue, evaluation);
            alarmCount++;
        }
        String taskStatus = next == null ? TaskStatus.COMPLETED.name() : TaskStatus.RUNNING.name();
        LambdaUpdateWrapper<InspectionTask> taskUpdate = new LambdaUpdateWrapper<InspectionTask>()
                .eq(InspectionTask::getId, taskId)
                .eq(InspectionTask::getStatus, TaskStatus.RUNNING.name())
                .set(InspectionTask::getCompletedPoints, completedPoints)
                .set(InspectionTask::getAlarmCount, alarmCount)
                .set(InspectionTask::getStatus, taskStatus)
                .set(InspectionTask::getUpdatedAt, now);
        if (next == null) {
            taskUpdate.set(InspectionTask::getFinishedAt, now);
        }
        int taskUpdated = taskMapper.update(null, taskUpdate);
        if (taskUpdated == 0) {
            throw BusinessException.conflict("任务状态已变化，请刷新后重试");
        }

        Map<String, Object> progress = new LinkedHashMap<>();
        progress.put("taskId", taskId);
        progress.put("status", taskStatus);
        progress.put("completedPoints", completedPoints);
        progress.put("totalPoints", task.getTotalPoints());
        progress.put("currentPointName", next == null ? null : next.getPointName());
        eventPublisher.publishAfterCommit("task.progress", progress);

        log.info("Result reported taskId={} seq={} reading={} abnormal={} taskStatus={}",
                taskId, seq, readingValue, evaluation.abnormal(), taskStatus);
        return new ResultReportResponse(seq.intValue(), evaluation.abnormal(), taskStatus, completedPoints,
                task.getTotalPoints(), next == null ? null : next.getSeq());
    }

    private ResultReportResponse idempotentResponse(InspectionTask task, TaskResult result) {
        InspectionTask latestTask = taskMapper.selectById(task.getId());
        TaskResult running = resultMapper.selectList(new LambdaQueryWrapper<TaskResult>()
                        .eq(TaskResult::getTaskId, task.getId())
                        .eq(TaskResult::getStatus, ResultStatus.RUNNING.name())
                        .orderByAsc(TaskResult::getSeq).last("LIMIT 1"))
                .stream().findFirst().orElse(null);
        return new ResultReportResponse(result.getSeq(),
                result.getIsAbnormal() != null && result.getIsAbnormal() == 1,
                latestTask.getStatus(), latestTask.getCompletedPoints(), latestTask.getTotalPoints(),
                running == null ? null : running.getSeq());
    }

    private void validateReading(TaskResult result, BigDecimal readingValue) {
        if (readingValue == null) {
            throw BusinessException.badRequest("读数不能为空");
        }
        if ("BOOLEAN".equals(result.getValueType())) {
            if (readingValue.compareTo(BigDecimal.ZERO) != 0 && readingValue.compareTo(BigDecimal.ONE) != 0) {
                throw BusinessException.badRequest("开关量读数只能为 0 或 1");
            }
            return;
        }
        BigDecimal normalized = readingValue.stripTrailingZeros();
        if (normalized.scale() > 3) {
            throw BusinessException.badRequest("读数最多保留 3 位小数");
        }
        if (normalized.abs().compareTo(MAX_READING) > 0) {
            throw BusinessException.badRequest("读数超出允许范围");
        }
    }
}
