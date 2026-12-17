package com.example.inspection.task;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.example.inspection.common.BusinessException;
import com.example.inspection.common.enums.ResultStatus;
import com.example.inspection.common.enums.TaskStatus;
import com.example.inspection.events.EventPublisher;
import com.example.inspection.task.entity.InspectionTask;
import com.example.inspection.task.entity.TaskResult;
import com.example.inspection.task.mapper.InspectionTaskMapper;
import com.example.inspection.task.mapper.TaskResultMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 任务状态流转的中心服务，使用条件更新，确保用户取消与调度器/设备处理不会同时生效。
 */
@Service
@RequiredArgsConstructor
public class TaskStateService {

    private final InspectionTaskMapper taskMapper;
    private final TaskResultMapper resultMapper;
    private final EventPublisher eventPublisher;

    @Transactional
    public void cancelTask(Long taskId) {
        InspectionTask task = taskMapper.selectById(taskId);
        if (task == null) {
            throw BusinessException.notFound("任务不存在");
        }
        if (!TaskStatus.PENDING.name().equals(task.getStatus())
                && !TaskStatus.RUNNING.name().equals(task.getStatus())) {
            throw BusinessException.conflict("当前状态不可取消");
        }
        int updated = taskMapper.update(null, new LambdaUpdateWrapper<InspectionTask>()
                .eq(InspectionTask::getId, taskId)
                .in(InspectionTask::getStatus, TaskStatus.PENDING.name(), TaskStatus.RUNNING.name())
                .set(InspectionTask::getStatus, TaskStatus.CANCELLED.name())
                .set(InspectionTask::getFinishedAt, LocalDateTime.now()));
        if (updated == 0) {
            throw BusinessException.conflict("当前状态不可取消");
        }
        skipUnfinishedResults(taskId);
        publishProgress(task, TaskStatus.CANCELLED, null);
    }

    /**
     * 将机器人所有未结束的任务置为失败（机器人被停用时使用）。
     */
    @Transactional
    public void failRobotTasks(Long robotId, String reason) {
        List<InspectionTask> activeTasks = taskMapper.selectList(new LambdaQueryWrapper<InspectionTask>()
                .eq(InspectionTask::getRobotId, robotId)
                .in(InspectionTask::getStatus, TaskStatus.PENDING.name(), TaskStatus.RUNNING.name()));
        for (InspectionTask task : activeTasks) {
            int updated = taskMapper.update(null, new LambdaUpdateWrapper<InspectionTask>()
                    .eq(InspectionTask::getId, task.getId())
                    .in(InspectionTask::getStatus, TaskStatus.PENDING.name(), TaskStatus.RUNNING.name())
                    .set(InspectionTask::getStatus, TaskStatus.FAILED.name())
                    .set(InspectionTask::getFailReason, reason)
                    .set(InspectionTask::getFinishedAt, LocalDateTime.now()));
            if (updated > 0) {
                skipUnfinishedResults(task.getId());
                publishProgress(task, TaskStatus.FAILED, null);
            }
        }
    }

    private void skipUnfinishedResults(Long taskId) {
        resultMapper.update(null, new LambdaUpdateWrapper<TaskResult>()
                .eq(TaskResult::getTaskId, taskId)
                .in(TaskResult::getStatus, ResultStatus.PENDING.name(), ResultStatus.RUNNING.name())
                .set(TaskResult::getStatus, ResultStatus.SKIPPED.name()));
    }

    /**
     * 启动 PENDING 任务：任务置为 RUNNING，并把第一条结果行置为 RUNNING。
     * 若其他状态流转（如取消）已经先成功，则返回 false。
     */
    @Transactional
    public boolean startTask(Long taskId) {
        InspectionTask task = taskMapper.selectById(taskId);
        if (task == null) {
            return false;
        }
        LocalDateTime now = LocalDateTime.now();
        int updated = taskMapper.update(null, new LambdaUpdateWrapper<InspectionTask>()
                .eq(InspectionTask::getId, taskId)
                .eq(InspectionTask::getStatus, TaskStatus.PENDING.name())
                .set(InspectionTask::getStatus, TaskStatus.RUNNING.name())
                .set(InspectionTask::getStartedAt, now));
        if (updated == 0) {
            return false;
        }
        TaskResult first = resultMapper.selectList(new LambdaQueryWrapper<TaskResult>()
                        .eq(TaskResult::getTaskId, taskId)
                        .eq(TaskResult::getStatus, ResultStatus.PENDING.name())
                        .orderByAsc(TaskResult::getSeq).last("LIMIT 1"))
                .stream().findFirst().orElse(null);
        if (first != null) {
            resultMapper.update(null, new LambdaUpdateWrapper<TaskResult>()
                    .eq(TaskResult::getId, first.getId())
                    .eq(TaskResult::getStatus, ResultStatus.PENDING.name())
                    .set(TaskResult::getStatus, ResultStatus.RUNNING.name())
                    .set(TaskResult::getUpdatedAt, now));
        }
        publishProgress(task, TaskStatus.RUNNING, first == null ? null : first.getPointName());
        return true;
    }

    /**
     * 将单个未结束任务置为失败，并跳过剩余的结果行。
     */
    @Transactional
    public void failTask(Long taskId, String reason) {
        InspectionTask task = taskMapper.selectById(taskId);
        int updated = taskMapper.update(null, new LambdaUpdateWrapper<InspectionTask>()
                .eq(InspectionTask::getId, taskId)
                .in(InspectionTask::getStatus, TaskStatus.PENDING.name(), TaskStatus.RUNNING.name())
                .set(InspectionTask::getStatus, TaskStatus.FAILED.name())
                .set(InspectionTask::getFailReason, reason)
                .set(InspectionTask::getFinishedAt, LocalDateTime.now()));
        if (updated > 0) {
            skipUnfinishedResults(taskId);
            if (task != null) {
                publishProgress(task, TaskStatus.FAILED, null);
            }
        }
    }

    private void publishProgress(InspectionTask task, TaskStatus status, String currentPointName) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("taskId", task.getId());
        data.put("status", status.name());
        data.put("completedPoints", task.getCompletedPoints());
        data.put("totalPoints", task.getTotalPoints());
        data.put("currentPointName", currentPointName);
        eventPublisher.publishAfterCommit("task.progress", data);
    }
}
