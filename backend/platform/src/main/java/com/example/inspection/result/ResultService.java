package com.example.inspection.result;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.inspection.common.BusinessException;
import com.example.inspection.common.PageResult;
import com.example.inspection.common.enums.ResultStatus;
import com.example.inspection.point.mapper.InspectionPointMapper;
import com.example.inspection.result.dto.ResultDetailVO;
import com.example.inspection.result.dto.ResultVO;
import com.example.inspection.result.entity.InspectionImage;
import com.example.inspection.result.mapper.InspectionImageMapper;
import com.example.inspection.robot.entity.Robot;
import com.example.inspection.robot.mapper.RobotMapper;
import com.example.inspection.task.dto.ImageVO;
import com.example.inspection.task.entity.InspectionTask;
import com.example.inspection.task.entity.TaskResult;
import com.example.inspection.task.mapper.InspectionTaskMapper;
import com.example.inspection.task.mapper.TaskResultMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ResultService {

    private final TaskResultMapper resultMapper;
    private final InspectionTaskMapper taskMapper;
    private final RobotMapper robotMapper;
    private final InspectionImageMapper imageMapper;
    private final InspectionPointMapper pointMapper;

    @Value("${app.image.url-prefix:/files/images}")
    private String imageUrlPrefix;

    public PageResult<ResultVO> list(long page, long size, Long pointId, Long robotId, Long taskId,
                                     Boolean abnormal, LocalDate dateFrom, LocalDate dateTo, String keyword) {
        LambdaQueryWrapper<TaskResult> wrapper = buildFilter(pointId, robotId, taskId, abnormal, dateFrom, dateTo, keyword);
        if (wrapper == null) {
            return PageResult.of(List.of(), 0, page, size);
        }
        wrapper.orderByDesc(TaskResult::getExecutedAt).orderByDesc(TaskResult::getId);
        Page<TaskResult> result = resultMapper.selectPage(
                new Page<>(Math.max(1, page), Math.min(100, Math.max(1, size))), wrapper);
        return PageResult.of(toVOs(result.getRecords()), result.getTotal(), result.getCurrent(), result.getSize());
    }

    public ResultDetailVO getDetail(Long id) {
        TaskResult result = resultMapper.selectById(id);
        if (result == null || !ResultStatus.DONE.name().equals(result.getStatus())) {
            throw BusinessException.notFound("结果不存在");
        }
        ResultVO base = toVOs(List.of(result)).get(0);
        ResultDetailVO detail = new ResultDetailVO();
        BeanUtils.copyProperties(base, detail);
        List<ImageVO> images = imageMapper.selectList(new LambdaQueryWrapper<InspectionImage>()
                        .eq(InspectionImage::getResultId, id).orderByAsc(InspectionImage::getCapturedAt))
                .stream()
                .map(image -> new ImageVO(image.getId(), imageUrl(image.getFilePath()), image.getCapturedAt()))
                .toList();
        detail.setImages(images);
        return detail;
    }

    /**
     * Builds the shared filter used by both the list API and Excel export.
     * Returns null when a robot filter matches no tasks.
     */
    public LambdaQueryWrapper<TaskResult> buildFilter(Long pointId, Long robotId, Long taskId, Boolean abnormal,
                                                      LocalDate dateFrom, LocalDate dateTo, String keyword) {
        LambdaQueryWrapper<TaskResult> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(TaskResult::getStatus, ResultStatus.DONE.name());
        if (pointId != null) {
            wrapper.eq(TaskResult::getPointId, pointId);
        }
        if (taskId != null) {
            wrapper.eq(TaskResult::getTaskId, taskId);
        }
        if (robotId != null) {
            List<Long> taskIds = taskMapper.selectList(new LambdaQueryWrapper<InspectionTask>()
                            .select(InspectionTask::getId).eq(InspectionTask::getRobotId, robotId))
                    .stream().map(InspectionTask::getId).toList();
            if (taskIds.isEmpty()) {
                return null;
            }
            wrapper.in(TaskResult::getTaskId, taskIds);
        }
        if (abnormal != null) {
            wrapper.eq(TaskResult::getIsAbnormal, abnormal ? 1 : 0);
        }
        if (dateFrom != null) {
            wrapper.ge(TaskResult::getExecutedAt, dateFrom.atStartOfDay());
        }
        if (dateTo != null) {
            wrapper.lt(TaskResult::getExecutedAt, dateTo.plusDays(1).atStartOfDay());
        }
        if (StringUtils.hasText(keyword)) {
            List<Long> matchedTaskIds = taskMapper.selectList(new LambdaQueryWrapper<InspectionTask>()
                            .select(InspectionTask::getId).like(InspectionTask::getTaskNo, keyword))
                    .stream().map(InspectionTask::getId).toList();
            wrapper.and(w -> {
                w.like(TaskResult::getPointName, keyword);
                if (!matchedTaskIds.isEmpty()) {
                    w.or().in(TaskResult::getTaskId, matchedTaskIds);
                }
            });
        }
        return wrapper;
    }

    List<ResultVO> toVOs(List<TaskResult> results) {
        if (results.isEmpty()) {
            return List.of();
        }
        List<Long> taskIds = results.stream().map(TaskResult::getTaskId).distinct().toList();
        Map<Long, InspectionTask> tasks = taskMapper.selectBatchIds(taskIds).stream()
                .collect(Collectors.toMap(InspectionTask::getId, Function.identity()));
        List<Long> robotIds = tasks.values().stream().map(InspectionTask::getRobotId).distinct().toList();
        Map<Long, Robot> robots = robotIds.isEmpty() ? Map.of()
                : robotMapper.selectBatchIds(robotIds).stream()
                .collect(Collectors.toMap(Robot::getId, Function.identity()));
        List<Long> resultIds = results.stream().map(TaskResult::getId).toList();
        Map<Long, String> firstImages = new java.util.HashMap<>();
        imageMapper.selectList(new LambdaQueryWrapper<InspectionImage>()
                        .in(InspectionImage::getResultId, resultIds)
                        .orderByAsc(InspectionImage::getCapturedAt))
                .forEach(image -> firstImages.putIfAbsent(image.getResultId(), imageUrl(image.getFilePath())));

        List<ResultVO> list = new ArrayList<>();
        for (TaskResult result : results) {
            InspectionTask task = tasks.get(result.getTaskId());
            Robot robot = task == null ? null : robots.get(task.getRobotId());
            ResultVO vo = new ResultVO();
            BeanUtils.copyProperties(result, vo);
            vo.setIsAbnormal(result.getIsAbnormal() != null && result.getIsAbnormal() == 1);
            vo.setImageUrl(firstImages.get(result.getId()));
            if (task != null) {
                vo.setTaskNo(task.getTaskNo());
                vo.setTaskName(task.getName());
                vo.setRobotId(task.getRobotId());
            }
            vo.setRobotName(robot == null ? null : robot.getName());
            list.add(vo);
        }
        return list;
    }

    String imageUrl(String filePath) {
        String prefix = imageUrlPrefix == null ? "/files/images" : imageUrlPrefix;
        if (prefix.endsWith("/")) {
            prefix = prefix.substring(0, prefix.length() - 1);
        }
        return prefix + "/" + (filePath == null ? "" : filePath.replaceAll("^/+", ""));
    }
}
