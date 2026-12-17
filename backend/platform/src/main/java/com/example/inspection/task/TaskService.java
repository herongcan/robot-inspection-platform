package com.example.inspection.task;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.inspection.common.BusinessException;
import com.example.inspection.common.PageResult;
import com.example.inspection.common.enums.ResultStatus;
import com.example.inspection.common.enums.RobotStatus;
import com.example.inspection.common.enums.ScheduleType;
import com.example.inspection.common.enums.TaskStatus;
import com.example.inspection.point.entity.InspectionPoint;
import com.example.inspection.point.mapper.InspectionPointMapper;
import com.example.inspection.rbac.entity.SysUser;
import com.example.inspection.rbac.mapper.SysUserMapper;
import com.example.inspection.result.entity.InspectionImage;
import com.example.inspection.result.mapper.InspectionImageMapper;
import com.example.inspection.robot.entity.Robot;
import com.example.inspection.robot.mapper.RobotMapper;
import com.example.inspection.route.entity.InspectionRoute;
import com.example.inspection.route.entity.RoutePoint;
import com.example.inspection.route.mapper.InspectionRouteMapper;
import com.example.inspection.route.mapper.RoutePointMapper;
import com.example.inspection.security.LoginUser;
import com.example.inspection.task.dto.ActiveTaskVO;
import com.example.inspection.task.dto.CreateTaskRequest;
import com.example.inspection.task.dto.ImageVO;
import com.example.inspection.task.dto.ProgressVO;
import com.example.inspection.task.dto.ResultItemVO;
import com.example.inspection.task.dto.TaskDetailVO;
import com.example.inspection.task.dto.TaskVO;
import com.example.inspection.task.entity.InspectionTask;
import com.example.inspection.task.entity.TaskResult;
import com.example.inspection.task.mapper.InspectionTaskMapper;
import com.example.inspection.task.mapper.TaskResultMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class TaskService {

    private static final DateTimeFormatter TASK_NO_TIME = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final InspectionTaskMapper taskMapper;
    private final TaskResultMapper resultMapper;
    private final InspectionImageMapper imageMapper;
    private final RobotMapper robotMapper;
    private final InspectionRouteMapper routeMapper;
    private final RoutePointMapper routePointMapper;
    private final InspectionPointMapper pointMapper;
    private final SysUserMapper userMapper;
    private final TaskStateService taskStateService;

    @Value("${app.image.url-prefix:/files/images}")
    private String imageUrlPrefix;

    @Transactional
    public TaskDetailVO create(CreateTaskRequest request, LoginUser currentUser) {
        Robot robot = robotMapper.selectById(request.robotId());
        if (robot == null) {
            throw BusinessException.notFound("机器人不存在");
        }
        InspectionRoute route = routeMapper.selectById(request.routeId());
        if (route == null) {
            throw BusinessException.notFound("路线不存在");
        }
        if (robot.getEnabled() == null || robot.getEnabled() != 1) {
            throw BusinessException.conflict("机器人已停用");
        }
        if (route.getEnabled() == null || route.getEnabled() != 1) {
            throw BusinessException.conflict("路线已停用");
        }

        ScheduleType scheduleType;
        try {
            scheduleType = ScheduleType.valueOf(request.scheduleType());
        } catch (IllegalArgumentException e) {
            throw BusinessException.badRequest("执行方式不合法");
        }

        Long activeCount = taskMapper.selectCount(new LambdaQueryWrapper<InspectionTask>()
                .eq(InspectionTask::getRobotId, robot.getId())
                .in(InspectionTask::getStatus, TaskStatus.PENDING.name(), TaskStatus.RUNNING.name()));
        if (activeCount != null && activeCount > 0) {
            throw BusinessException.conflict("机器人存在未结束任务");
        }

        LocalDateTime now = LocalDateTime.now();
        LocalDateTime scheduledAt = null;
        if (scheduleType == ScheduleType.IMMEDIATE) {
            if (!RobotStatus.ONLINE.name().equals(robot.getStatus())) {
                throw BusinessException.conflict("机器人当前不在线，无法立即执行");
            }
        } else {
            scheduledAt = request.scheduledAt();
            if (scheduledAt == null) {
                throw BusinessException.badRequest("定时任务必须指定执行时间");
            }
            if (!scheduledAt.isAfter(now)) {
                throw BusinessException.badRequest("定时执行时间必须晚于当前时间");
            }
        }

        RouteSnapshot snapshot = loadRouteSnapshot(route);

        InspectionTask task = new InspectionTask();
        task.setTaskNo(generateTaskNo());
        task.setName(request.name().trim());
        task.setRobotId(robot.getId());
        task.setRouteId(route.getId());
        task.setScheduleType(scheduleType.name());
        task.setScheduledAt(scheduledAt);
        task.setStatus(TaskStatus.PENDING.name());
        task.setTotalPoints(snapshot.routePoints().size());
        task.setCompletedPoints(0);
        task.setAlarmCount(0);
        task.setCreatedBy(currentUser.getId());
        taskMapper.insert(task);
        insertTaskResults(task, snapshot);
        return getDetail(task.getId());
    }

    /**
     * 创建由巡检计划生成的任务。调用方（计划调度器或手动触发）已选择好一台在线且空闲的机器人。
     */
    @Transactional
    public TaskDetailVO createFromPlan(Long planId, Long robotId, Long routeId, String name,
                                       Long createdBy, String triggerKey) {
        Robot robot = robotMapper.selectById(robotId);
        if (robot == null) {
            throw BusinessException.notFound("机器人不存在");
        }
        InspectionRoute route = routeMapper.selectById(routeId);
        if (route == null) {
            throw BusinessException.notFound("路线不存在");
        }
        if (robot.getEnabled() == null || robot.getEnabled() != 1) {
            throw BusinessException.conflict("机器人已停用");
        }
        if (route.getEnabled() == null || route.getEnabled() != 1) {
            throw BusinessException.conflict("路线已停用");
        }
        if (!RobotStatus.ONLINE.name().equals(robot.getStatus())) {
            throw BusinessException.conflict("机器人当前不在线");
        }
        Long activeCount = taskMapper.selectCount(new LambdaQueryWrapper<InspectionTask>()
                .eq(InspectionTask::getRobotId, robot.getId())
                .in(InspectionTask::getStatus, TaskStatus.PENDING.name(), TaskStatus.RUNNING.name()));
        if (activeCount != null && activeCount > 0) {
            throw BusinessException.conflict("机器人存在未结束任务");
        }

        RouteSnapshot snapshot = loadRouteSnapshot(route);
        InspectionTask task = new InspectionTask();
        task.setTaskNo(generateTaskNo());
        String taskName = name == null ? "巡检计划任务" : name.trim();
        task.setName(taskName.length() > 100 ? taskName.substring(0, 100) : taskName);
        task.setRobotId(robot.getId());
        task.setRouteId(route.getId());
        task.setPlanId(planId);
        task.setTriggerKey(triggerKey);
        task.setScheduleType(ScheduleType.IMMEDIATE.name());
        task.setStatus(TaskStatus.PENDING.name());
        task.setTotalPoints(snapshot.routePoints().size());
        task.setCompletedPoints(0);
        task.setAlarmCount(0);
        task.setCreatedBy(createdBy);
        taskMapper.insert(task);
        insertTaskResults(task, snapshot);
        return getDetail(task.getId());
    }

    private RouteSnapshot loadRouteSnapshot(InspectionRoute route) {
        List<RoutePoint> routePoints = routePointMapper.selectList(new LambdaQueryWrapper<RoutePoint>()
                .eq(RoutePoint::getRouteId, route.getId())
                .orderByAsc(RoutePoint::getSeq));
        if (routePoints.isEmpty()) {
            throw BusinessException.conflict("路线未配置点位");
        }
        List<Long> pointIds = routePoints.stream().map(RoutePoint::getPointId).distinct().toList();
        Map<Long, InspectionPoint> points = pointMapper.selectBatchIds(pointIds).stream()
                .collect(Collectors.toMap(InspectionPoint::getId, Function.identity()));
        for (RoutePoint routePoint : routePoints) {
            InspectionPoint point = points.get(routePoint.getPointId());
            if (point == null) {
                throw BusinessException.conflict("路线包含不存在的点位");
            }
            if (point.getEnabled() == null || point.getEnabled() != 1) {
                throw BusinessException.conflict("路线包含已停用点位，请先更新路线配置");
            }
        }
        return new RouteSnapshot(routePoints, points);
    }

    private void insertTaskResults(InspectionTask task, RouteSnapshot snapshot) {
        int seq = 1;
        for (RoutePoint routePoint : snapshot.routePoints()) {
            InspectionPoint point = snapshot.points().get(routePoint.getPointId());
            TaskResult result = new TaskResult();
            result.setTaskId(task.getId());
            result.setPointId(point.getId());
            result.setSeq(seq++);
            result.setPointName(point.getName());
            result.setPointType(point.getPointType());
            result.setValueType(point.getValueType());
            result.setUnit(point.getUnit());
            result.setNormalMin(point.getNormalMin());
            result.setNormalMax(point.getNormalMax());
            result.setCriticalMin(point.getCriticalMin());
            result.setCriticalMax(point.getCriticalMax());
            result.setExpectedValue(point.getExpectedValue());
            result.setCaptureImage(point.getCaptureImage());
            result.setDwellSeconds(routePoint.getDwellSeconds() == null ? 3 : routePoint.getDwellSeconds());
            result.setStatus(ResultStatus.PENDING.name());
            result.setIsAbnormal(0);
            resultMapper.insert(result);
        }
    }

    private record RouteSnapshot(List<RoutePoint> routePoints, Map<Long, InspectionPoint> points) {
    }

    public PageResult<TaskVO> list(long page, long size, String status, Long robotId, String keyword,
                                   LocalDate dateFrom, LocalDate dateTo) {
        LambdaQueryWrapper<InspectionTask> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(status)) {
            wrapper.eq(InspectionTask::getStatus, status);
        }
        if (robotId != null) {
            wrapper.eq(InspectionTask::getRobotId, robotId);
        }
        if (StringUtils.hasText(keyword)) {
            wrapper.and(w -> w.like(InspectionTask::getTaskNo, keyword).or().like(InspectionTask::getName, keyword));
        }
        if (dateFrom != null) {
            wrapper.ge(InspectionTask::getCreatedAt, dateFrom.atStartOfDay());
        }
        if (dateTo != null) {
            wrapper.lt(InspectionTask::getCreatedAt, dateTo.plusDays(1).atStartOfDay());
        }
        wrapper.orderByDesc(InspectionTask::getCreatedAt);
        Page<InspectionTask> result = taskMapper.selectPage(
                new Page<>(Math.max(1, page), Math.min(100, Math.max(1, size))), wrapper);

        List<InspectionTask> records = result.getRecords();
        Map<Long, String> robotNames = selectNames(records.stream().map(InspectionTask::getRobotId).toList(),
                robotMapper::selectBatchIds, Robot::getId, Robot::getName);
        Map<Long, String> routeNames = selectNames(records.stream().map(InspectionTask::getRouteId).toList(),
                routeMapper::selectBatchIds, InspectionRoute::getId, InspectionRoute::getName);
        Map<Long, String> userNames = selectNames(records.stream().map(InspectionTask::getCreatedBy).toList(),
                userMapper::selectBatchIds, SysUser::getId, SysUser::getDisplayName);

        List<TaskVO> list = records.stream()
                .map(task -> fillTaskVO(new TaskVO(), task,
                        robotNames.get(task.getRobotId()),
                        routeNames.get(task.getRouteId()),
                        userNames.get(task.getCreatedBy())))
                .toList();
        return PageResult.of(list, result.getTotal(), result.getCurrent(), result.getSize());
    }

    public TaskDetailVO getDetail(Long id) {
        InspectionTask task = requireTask(id);
        TaskDetailVO vo = new TaskDetailVO();
        fillTaskVO(vo, task, robotName(task.getRobotId()), routeName(task.getRouteId()), userName(task.getCreatedBy()));
        vo.setRemark(task.getRemark());

        List<TaskResult> results = resultMapper.selectList(new LambdaQueryWrapper<TaskResult>()
                .eq(TaskResult::getTaskId, id).orderByAsc(TaskResult::getSeq));
        Map<Long, List<ImageVO>> imagesByResult = Collections.emptyMap();
        if (!results.isEmpty()) {
            List<Long> resultIds = results.stream().map(TaskResult::getId).toList();
            List<InspectionImage> images = imageMapper.selectList(new LambdaQueryWrapper<InspectionImage>()
                    .in(InspectionImage::getResultId, resultIds).orderByAsc(InspectionImage::getCapturedAt));
            imagesByResult = images.stream().collect(Collectors.groupingBy(
                    InspectionImage::getResultId,
                    Collectors.mapping(image -> new ImageVO(image.getId(), imageUrl(image.getFilePath()), image.getCapturedAt()),
                            Collectors.toList())));
        }

        Map<Long, List<ImageVO>> finalImagesByResult = imagesByResult;
        List<ResultItemVO> items = results.stream().map(result -> {
            ResultItemVO item = new ResultItemVO();
            BeanUtils.copyProperties(result, item);
            item.setCaptureImage(result.getCaptureImage() != null && result.getCaptureImage() == 1);
            item.setIsAbnormal(result.getIsAbnormal() != null && result.getIsAbnormal() == 1);
            item.setImages(finalImagesByResult.getOrDefault(result.getId(), new ArrayList<>()));
            return item;
        }).toList();
        vo.setResults(items);
        return vo;
    }

    public ProgressVO getProgress(Long id) {
        InspectionTask task = requireTask(id);
        TaskResult current = resultMapper.selectList(new LambdaQueryWrapper<TaskResult>()
                        .eq(TaskResult::getTaskId, id)
                        .eq(TaskResult::getStatus, ResultStatus.RUNNING.name())
                        .orderByAsc(TaskResult::getSeq).last("LIMIT 1"))
                .stream().findFirst().orElse(null);
        Robot robot = robotMapper.selectById(task.getRobotId());
        ProgressVO.RobotProgress robotProgress = robot == null ? null
                : new ProgressVO.RobotProgress(robot.getId(), robot.getStatus(), robot.getBattery(),
                robot.getPositionX(), robot.getPositionY());
        return new ProgressVO(task.getId(), task.getStatus(), task.getTotalPoints(), task.getCompletedPoints(),
                current == null ? null : current.getPointName(), robotProgress);
    }

    @Transactional
    public TaskVO cancel(Long id) {
        requireTask(id);
        taskStateService.cancelTask(id);
        return toTaskVO(requireTask(id));
    }

    public ActiveTaskVO findActiveTask(Long robotId) {
        InspectionTask task = taskMapper.selectList(new LambdaQueryWrapper<InspectionTask>()
                        .eq(InspectionTask::getRobotId, robotId)
                        .in(InspectionTask::getStatus, TaskStatus.PENDING.name(), TaskStatus.RUNNING.name())
                        .orderByDesc(InspectionTask::getId).last("LIMIT 1"))
                .stream().findFirst().orElse(null);
        return task == null ? null : new ActiveTaskVO(task.getId(), task.getTaskNo(), task.getName(),
                task.getStatus(), task.getTotalPoints(), task.getCompletedPoints());
    }

    private InspectionTask requireTask(Long id) {
        InspectionTask task = taskMapper.selectById(id);
        if (task == null) {
            throw BusinessException.notFound("任务不存在");
        }
        return task;
    }

    private TaskVO toTaskVO(InspectionTask task) {
        TaskVO vo = new TaskVO();
        return fillTaskVO(vo, task, robotName(task.getRobotId()), routeName(task.getRouteId()), userName(task.getCreatedBy()));
    }

    private TaskVO fillTaskVO(TaskVO vo, InspectionTask task, String robotName, String routeName, String createdByName) {
        BeanUtils.copyProperties(task, vo);
        vo.setRobotName(robotName);
        vo.setRouteName(routeName);
        vo.setCreatedByName(createdByName);
        return vo;
    }

    private String robotName(Long id) {
        Robot robot = robotMapper.selectById(id);
        return robot == null ? null : robot.getName();
    }

    private String routeName(Long id) {
        InspectionRoute route = routeMapper.selectById(id);
        return route == null ? null : route.getName();
    }

    private String userName(Long id) {
        SysUser user = userMapper.selectById(id);
        return user == null ? null : user.getDisplayName();
    }

    private <T> Map<Long, String> selectNames(List<Long> ids,
                                              Function<List<Long>, List<T>> loader,
                                              Function<T, Long> idGetter,
                                              Function<T, String> nameGetter) {
        List<Long> distinctIds = ids.stream().filter(java.util.Objects::nonNull).distinct().toList();
        if (distinctIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return loader.apply(distinctIds).stream()
                .collect(Collectors.toMap(idGetter, nameGetter, (a, b) -> a));
    }

    private String imageUrl(String filePath) {
        String prefix = imageUrlPrefix == null ? "/files/images" : imageUrlPrefix;
        if (prefix.endsWith("/")) {
            prefix = prefix.substring(0, prefix.length() - 1);
        }
        String path = filePath == null ? "" : filePath.replaceAll("^/+", "");
        return prefix + "/" + path;
    }

    private String generateTaskNo() {
        return "T" + LocalDateTime.now().format(TASK_NO_TIME)
                + String.format("%03d", ThreadLocalRandom.current().nextInt(0, 1000));
    }
}
