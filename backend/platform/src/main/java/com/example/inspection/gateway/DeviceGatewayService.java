package com.example.inspection.gateway;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.inspection.common.enums.ResultStatus;
import com.example.inspection.common.enums.TaskStatus;
import com.example.inspection.gateway.dto.DeviceTaskEnvelope;
import com.example.inspection.gateway.dto.DeviceTaskPayload;
import com.example.inspection.gateway.dto.DeviceTaskPoint;
import com.example.inspection.gateway.dto.HeartbeatRequest;
import com.example.inspection.gateway.dto.ImageUploadResponse;
import com.example.inspection.gateway.dto.ResultReportRequest;
import com.example.inspection.pipeline.ResultReportService;
import com.example.inspection.pipeline.dto.ResultReportResponse;
import com.example.inspection.point.entity.InspectionPoint;
import com.example.inspection.point.mapper.InspectionPointMapper;
import com.example.inspection.result.ImageStorageService;
import com.example.inspection.robot.entity.Robot;
import com.example.inspection.task.entity.InspectionTask;
import com.example.inspection.task.entity.TaskResult;
import com.example.inspection.task.mapper.InspectionTaskMapper;
import com.example.inspection.task.mapper.TaskResultMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class DeviceGatewayService {

    private final HeartbeatService heartbeatService;
    private final InspectionTaskMapper taskMapper;
    private final TaskResultMapper resultMapper;
    private final InspectionPointMapper pointMapper;
    private final ResultReportService resultReportService;
    private final ImageStorageService imageStorageService;

    public LocalDateTime heartbeat(Robot robot, HeartbeatRequest request) {
        return heartbeatService.handle(robot, request);
    }

    public DeviceTaskEnvelope currentTask(Robot robot) {
        InspectionTask task = taskMapper.selectList(new LambdaQueryWrapper<InspectionTask>()
                        .eq(InspectionTask::getRobotId, robot.getId())
                        .eq(InspectionTask::getStatus, TaskStatus.RUNNING.name())
                        .orderByDesc(InspectionTask::getId).last("LIMIT 1"))
                .stream().findFirst().orElse(null);
        if (task == null) {
            return new DeviceTaskEnvelope(null);
        }
        List<TaskResult> results = resultMapper.selectList(new LambdaQueryWrapper<TaskResult>()
                .eq(TaskResult::getTaskId, task.getId()).orderByAsc(TaskResult::getSeq));
        List<Long> pointIds = results.stream().map(TaskResult::getPointId).distinct().toList();
        Map<Long, InspectionPoint> points = pointIds.isEmpty() ? Map.of()
                : pointMapper.selectBatchIds(pointIds).stream()
                .collect(Collectors.toMap(InspectionPoint::getId, Function.identity()));
        List<DeviceTaskPoint> devicePoints = results.stream().map(result -> {
            InspectionPoint point = points.get(result.getPointId());
            BigDecimal x = point == null ? BigDecimal.valueOf(50) : point.getPositionX();
            BigDecimal y = point == null ? BigDecimal.valueOf(50) : point.getPositionY();
            return new DeviceTaskPoint(result.getSeq(), result.getPointId(), result.getPointName(),
                    result.getPointType(), result.getValueType(), result.getUnit(),
                    result.getCaptureImage() != null && result.getCaptureImage() == 1,
                    result.getDwellSeconds(), x, y, result.getStatus());
        }).toList();
        TaskResult running = results.stream()
                .filter(result -> ResultStatus.RUNNING.name().equals(result.getStatus()))
                .findFirst().orElse(null);
        DeviceTaskPayload payload = new DeviceTaskPayload(task.getId(), task.getTaskNo(), task.getName(),
                task.getStartedAt(), task.getTotalPoints(), task.getCompletedPoints(),
                running == null ? null : running.getSeq(), devicePoints);
        return new DeviceTaskEnvelope(payload);
    }

    public ResultReportResponse reportResult(Robot robot, Long taskId, ResultReportRequest request) {
        return resultReportService.process(robot, taskId, request.seq(), request.readingValue());
    }

    public ImageUploadResponse uploadImage(Robot robot, Long taskId, Long seq, MultipartFile file) {
        return imageStorageService.save(robot, taskId, seq, file);
    }
}
