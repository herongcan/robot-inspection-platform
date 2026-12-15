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
 * Central task state transitions using conditional updates so that
 * user cancellation and scheduler/device processing never both win.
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
     * Fails all unfinished tasks of a robot (used when a robot is disabled).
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
     * Starts a PENDING task: RUNNING + first result RUNNING. Returns false when
     * another transition (e.g. cancel) already won.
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
     * Fails one unfinished task and skips its remaining result rows.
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
