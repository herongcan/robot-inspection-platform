package com.example.inspection.report;

import com.alibaba.excel.EasyExcel;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.inspection.alarm.entity.Alarm;
import com.example.inspection.alarm.mapper.AlarmMapper;
import com.example.inspection.common.BusinessException;
import com.example.inspection.point.entity.InspectionPoint;
import com.example.inspection.point.mapper.InspectionPointMapper;
import com.example.inspection.rbac.entity.SysUser;
import com.example.inspection.rbac.mapper.SysUserMapper;
import com.example.inspection.result.ResultService;
import com.example.inspection.robot.entity.Robot;
import com.example.inspection.robot.mapper.RobotMapper;
import com.example.inspection.task.entity.InspectionTask;
import com.example.inspection.task.entity.TaskResult;
import com.example.inspection.task.mapper.InspectionTaskMapper;
import com.example.inspection.task.mapper.TaskResultMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ReportService {

    private static final int MAX_EXPORT_ROWS = 10000;
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final ResultService resultService;
    private final TaskResultMapper resultMapper;
    private final InspectionTaskMapper taskMapper;
    private final RobotMapper robotMapper;
    private final InspectionPointMapper pointMapper;
    private final AlarmMapper alarmMapper;
    private final SysUserMapper userMapper;

    public byte[] exportResults(Long pointId, Long robotId, Long taskId, Boolean abnormal,
                                LocalDate dateFrom, LocalDate dateTo, String keyword) {
        LambdaQueryWrapper<TaskResult> wrapper = resultService.buildFilter(pointId, robotId, taskId, abnormal,
                dateFrom, dateTo, keyword);
        if (wrapper == null) {
            wrapper = new LambdaQueryWrapper<TaskResult>().eq(TaskResult::getId, -1L);
        }
        Long count = resultMapper.selectCount(wrapper);
        if (count != null && count > MAX_EXPORT_ROWS) {
            throw BusinessException.badRequest("导出条数超过 10000，请缩小筛选范围");
        }
        wrapper.orderByDesc(TaskResult::getExecutedAt).orderByDesc(TaskResult::getId).last("LIMIT " + MAX_EXPORT_ROWS);
        List<TaskResult> results = resultMapper.selectList(wrapper);

        Map<Long, InspectionTask> tasks = tasksOf(results);
        List<Long> robotIds = tasks.values().stream().map(InspectionTask::getRobotId).distinct().toList();
        Map<Long, Robot> robots = robotIds.isEmpty() ? Map.of()
                : robotMapper.selectBatchIds(robotIds).stream()
                .collect(Collectors.toMap(Robot::getId, Function.identity()));
        List<Long> pointIds = results.stream().map(TaskResult::getPointId).distinct().toList();
        Map<Long, InspectionPoint> points = pointIds.isEmpty() ? Map.of()
                : pointMapper.selectBatchIds(pointIds).stream()
                .collect(Collectors.toMap(InspectionPoint::getId, Function.identity()));

        List<List<String>> head = List.of(
                List.of("任务编号"), List.of("任务名称"), List.of("机器人"), List.of("点位编号"),
                List.of("点位名称"), List.of("点位类型"), List.of("读数"), List.of("单位"),
                List.of("是否异常"), List.of("异常说明"), List.of("执行时间"));
        List<List<Object>> rows = new ArrayList<>();
        for (TaskResult result : results) {
            InspectionTask task = tasks.get(result.getTaskId());
            Robot robot = task == null ? null : robots.get(task.getRobotId());
            InspectionPoint point = points.get(result.getPointId());
            List<Object> row = new ArrayList<>();
            row.add(text(task == null ? null : task.getTaskNo()));
            row.add(text(task == null ? null : task.getName()));
            row.add(text(robot == null ? null : robot.getName()));
            row.add(text(point == null ? null : point.getCode()));
            row.add(text(result.getPointName()));
            row.add(text(result.getPointType()));
            row.add(result.getReadingValue() == null ? "" : result.getReadingValue().toPlainString());
            row.add(text(result.getUnit()));
            row.add(result.getIsAbnormal() != null && result.getIsAbnormal() == 1 ? "是" : "否");
            row.add(text(result.getAbnormalReason()));
            row.add(format(result.getExecutedAt()));
            rows.add(row);
        }
        return writeExcel("巡检结果", head, rows);
    }

    public byte[] exportAlarms(String status, String level, Long robotId, Long pointId, Long taskId,
                               LocalDate dateFrom, LocalDate dateTo, String keyword) {
        LambdaQueryWrapper<Alarm> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(status)) {
            wrapper.eq(Alarm::getStatus, status);
        }
        if (StringUtils.hasText(level)) {
            wrapper.eq(Alarm::getAlarmLevel, level);
        }
        if (robotId != null) {
            wrapper.eq(Alarm::getRobotId, robotId);
        }
        if (pointId != null) {
            wrapper.eq(Alarm::getPointId, pointId);
        }
        if (taskId != null) {
            wrapper.eq(Alarm::getTaskId, taskId);
        }
        if (dateFrom != null) {
            wrapper.ge(Alarm::getCreatedAt, dateFrom.atStartOfDay());
        }
        if (dateTo != null) {
            wrapper.lt(Alarm::getCreatedAt, dateTo.plusDays(1).atStartOfDay());
        }
        if (StringUtils.hasText(keyword)) {
            List<Long> matchedResultIds = resultMapper.selectList(new LambdaQueryWrapper<TaskResult>()
                            .select(TaskResult::getId).like(TaskResult::getPointName, keyword))
                    .stream().map(TaskResult::getId).toList();
            wrapper.and(w -> {
                w.like(Alarm::getAlarmNo, keyword).or().like(Alarm::getTitle, keyword);
                if (!matchedResultIds.isEmpty()) {
                    w.or().in(Alarm::getResultId, matchedResultIds);
                }
            });
        }
        Long count = alarmMapper.selectCount(wrapper);
        if (count != null && count > MAX_EXPORT_ROWS) {
            throw BusinessException.badRequest("导出条数超过 10000，请缩小筛选范围");
        }
        wrapper.orderByDesc(Alarm::getCreatedAt).last("LIMIT " + MAX_EXPORT_ROWS);
        List<Alarm> alarms = alarmMapper.selectList(wrapper);

        Map<Long, Robot> robots = loadMap(alarms.stream().map(Alarm::getRobotId).toList(), robotMapper::selectBatchIds, Robot::getId);
        Map<Long, InspectionTask> tasks = loadMap(alarms.stream().map(Alarm::getTaskId).toList(), taskMapper::selectBatchIds, InspectionTask::getId);
        Map<Long, TaskResult> results = loadMap(alarms.stream().map(Alarm::getResultId).toList(), resultMapper::selectBatchIds, TaskResult::getId);
        Map<Long, SysUser> users = loadMap(alarms.stream()
                .flatMap(a -> java.util.stream.Stream.of(a.getAcknowledgedBy(), a.getClosedBy()))
                .filter(Objects::nonNull).toList(), userMapper::selectBatchIds, SysUser::getId);

        List<List<String>> head = List.of(
                List.of("告警编号"), List.of("级别"), List.of("标题"), List.of("描述"), List.of("状态"),
                List.of("机器人"), List.of("点位"), List.of("任务编号"), List.of("产生时间"),
                List.of("确认人"), List.of("确认时间"), List.of("关闭人"), List.of("关闭时间"));
        List<List<Object>> rows = new ArrayList<>();
        for (Alarm alarm : alarms) {
            Robot robot = robots.get(alarm.getRobotId());
            InspectionTask task = tasks.get(alarm.getTaskId());
            TaskResult result = results.get(alarm.getResultId());
            SysUser ackUser = alarm.getAcknowledgedBy() == null ? null : users.get(alarm.getAcknowledgedBy());
            SysUser closeUser = alarm.getClosedBy() == null ? null : users.get(alarm.getClosedBy());
            List<Object> row = new ArrayList<>();
            row.add(text(alarm.getAlarmNo()));
            row.add(text(alarm.getAlarmLevel()));
            row.add(text(alarm.getTitle()));
            row.add(text(alarm.getDescription()));
            row.add(text(alarm.getStatus()));
            row.add(text(robot == null ? null : robot.getName()));
            row.add(text(result == null ? null : result.getPointName()));
            row.add(text(task == null ? null : task.getTaskNo()));
            row.add(format(alarm.getCreatedAt()));
            row.add(text(ackUser == null ? null : ackUser.getDisplayName()));
            row.add(format(alarm.getAcknowledgedAt()));
            row.add(text(closeUser == null ? null : closeUser.getDisplayName()));
            row.add(format(alarm.getClosedAt()));
            rows.add(row);
        }
        return writeExcel("告警", head, rows);
    }

    private Map<Long, InspectionTask> tasksOf(List<TaskResult> results) {
        List<Long> taskIds = results.stream().map(TaskResult::getTaskId).distinct().toList();
        if (taskIds.isEmpty()) {
            return Map.of();
        }
        return taskMapper.selectBatchIds(taskIds).stream()
                .collect(Collectors.toMap(InspectionTask::getId, Function.identity()));
    }

    private <T> Map<Long, T> loadMap(List<Long> ids, Function<List<Long>, List<T>> loader, Function<T, Long> idGetter) {
        List<Long> distinct = ids.stream().filter(Objects::nonNull).distinct().toList();
        if (distinct.isEmpty()) {
            return new HashMap<>();
        }
        return loader.apply(distinct).stream().collect(Collectors.toMap(idGetter, Function.identity(), (a, b) -> a));
    }

    private byte[] writeExcel(String sheetName, List<List<String>> head, List<List<Object>> rows) {
        try (ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            EasyExcel.write(output).head(head).sheet(sheetName).doWrite(rows);
            return output.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Excel export failed", e);
        }
    }

    private String text(String value) {
        return value == null ? "" : value;
    }

    private String format(LocalDateTime value) {
        return value == null ? "" : value.format(TIME_FORMAT);
    }
}
