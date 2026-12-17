package com.example.inspection.robot;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.inspection.common.BusinessException;
import com.example.inspection.common.PageResult;
import com.example.inspection.common.enums.RobotStatus;
import com.example.inspection.common.enums.TaskStatus;
import com.example.inspection.robot.dto.RobotCreateRequest;
import com.example.inspection.robot.dto.RobotTokenVO;
import com.example.inspection.robot.dto.RobotUpdateRequest;
import com.example.inspection.robot.dto.RobotVO;
import com.example.inspection.robot.entity.Robot;
import com.example.inspection.robot.mapper.RobotMapper;
import com.example.inspection.task.TaskService;
import com.example.inspection.task.TaskStateService;
import com.example.inspection.task.dto.ActiveTaskVO;
import com.example.inspection.task.entity.InspectionTask;
import com.example.inspection.task.mapper.InspectionTaskMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class RobotService {

    private static final Set<String> SUPPORTED_PROTOCOLS = Set.of("MQTT", "HTTP", "TCP");

    private final RobotMapper robotMapper;
    private final InspectionTaskMapper taskMapper;
    private final TaskService taskService;
    private final TaskStateService taskStateService;

    public PageResult<RobotVO> list(long page, long size, String keyword, String status, Boolean enabled) {
        LambdaQueryWrapper<Robot> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(keyword)) {
            wrapper.and(w -> w.like(Robot::getCode, keyword).or().like(Robot::getName, keyword));
        }
        if (StringUtils.hasText(status)) {
            wrapper.eq(Robot::getStatus, status);
        }
        if (enabled != null) {
            wrapper.eq(Robot::getEnabled, enabled ? 1 : 0);
        }
        wrapper.orderByDesc(Robot::getCreatedAt);
        Page<Robot> result = robotMapper.selectPage(
                new Page<>(Math.max(1, page), Math.min(100, Math.max(1, size))), wrapper);

        Map<Long, ActiveTaskVO> activeTasks = activeTasks(result.getRecords().stream().map(Robot::getId).toList());
        List<RobotVO> list = result.getRecords().stream()
                .map(robot -> toVO(robot, activeTasks.get(robot.getId())))
                .toList();
        return PageResult.of(list, result.getTotal(), result.getCurrent(), result.getSize());
    }

    public RobotVO get(Long id) {
        Robot robot = requireRobot(id);
        return toVO(robot, taskService.findActiveTask(id));
    }

    @Transactional
    public RobotVO create(RobotCreateRequest request) {
        checkCodeUnique(request.code(), null);
        Robot robot = new Robot();
        robot.setCode(request.code());
        robot.setName(request.name());
        robot.setModel(request.model());
        robot.setProtocol(normalizeProtocol(request.protocol(), "MQTT"));
        robot.setRemark(request.remark());
        robot.setEnabled(1);
        robot.setStatus(RobotStatus.OFFLINE.name());
        robot.setBattery(100);
        robot.setPositionX(BigDecimal.valueOf(50));
        robot.setPositionY(BigDecimal.valueOf(50));
        robot.setAccessToken(generateToken());
        robotMapper.insert(robot);
        Robot saved = robotMapper.selectById(robot.getId());
        RobotVO vo = toVO(saved, null);
        vo.setDeviceToken(saved.getAccessToken());
        return vo;
    }

    @Transactional
    public RobotVO update(Long id, RobotUpdateRequest request) {
        Robot robot = requireRobot(id);
        checkCodeUnique(request.code(), id);
        boolean disabling = robot.getEnabled() != null && robot.getEnabled() == 1 && !request.enabled();

        Robot update = new Robot();
        update.setId(id);
        update.setCode(request.code());
        update.setName(request.name());
        update.setModel(request.model());
        update.setProtocol(normalizeProtocol(request.protocol(), robot.getProtocol()));
        update.setRemark(request.remark());
        update.setEnabled(request.enabled() ? 1 : 0);
        if (disabling) {
            update.setStatus(RobotStatus.OFFLINE.name());
        }
        robotMapper.updateById(update);
        if (disabling) {
            taskStateService.failRobotTasks(id, "机器人已停用");
        }
        return get(id);
    }

    @Transactional
    public void delete(Long id) {
        requireRobot(id);
        Long taskCount = taskMapper.selectCount(new LambdaQueryWrapper<InspectionTask>()
                .eq(InspectionTask::getRobotId, id));
        if (taskCount != null && taskCount > 0) {
            throw BusinessException.conflict("机器人存在关联任务，无法删除，可改为停用");
        }
        try {
            robotMapper.deleteById(id);
        } catch (DataIntegrityViolationException e) {
            throw BusinessException.conflict("机器人存在关联记录，无法删除，可改为停用");
        }
    }

    @Transactional
    public RobotTokenVO rotateToken(Long id) {
        requireRobot(id);
        Robot update = new Robot();
        update.setId(id);
        update.setAccessToken(generateToken());
        robotMapper.updateById(update);
        return new RobotTokenVO(update.getAccessToken());
    }

    private Map<Long, ActiveTaskVO> activeTasks(List<Long> robotIds) {
        if (robotIds.isEmpty()) {
            return Collections.emptyMap();
        }
        List<InspectionTask> tasks = taskMapper.selectList(new LambdaQueryWrapper<InspectionTask>()
                .in(InspectionTask::getRobotId, robotIds)
                .in(InspectionTask::getStatus, TaskStatus.PENDING.name(), TaskStatus.RUNNING.name())
                .orderByDesc(InspectionTask::getId));
        return tasks.stream().collect(Collectors.toMap(
                InspectionTask::getRobotId,
                task -> new ActiveTaskVO(task.getId(), task.getTaskNo(), task.getName(), task.getStatus(),
                        task.getTotalPoints(), task.getCompletedPoints()),
                (first, second) -> first));
    }

    private Robot requireRobot(Long id) {
        Robot robot = robotMapper.selectById(id);
        if (robot == null) {
            throw BusinessException.notFound("机器人不存在");
        }
        return robot;
    }

    private void checkCodeUnique(String code, Long excludeId) {
        LambdaQueryWrapper<Robot> wrapper = new LambdaQueryWrapper<Robot>().eq(Robot::getCode, code);
        if (excludeId != null) {
            wrapper.ne(Robot::getId, excludeId);
        }
        Long count = robotMapper.selectCount(wrapper);
        if (count != null && count > 0) {
            throw BusinessException.conflict("机器人编号已存在");
        }
    }

    private RobotVO toVO(Robot robot, ActiveTaskVO activeTask) {
        RobotVO vo = new RobotVO();
        BeanUtils.copyProperties(robot, vo);
        vo.setEnabled(robot.getEnabled() != null && robot.getEnabled() == 1);
        vo.setActiveTask(activeTask);
        return vo;
    }

    private String generateToken() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    private String normalizeProtocol(String requested, String fallback) {
        String protocol = StringUtils.hasText(requested) ? requested.trim().toUpperCase()
                : (StringUtils.hasText(fallback) ? fallback.trim().toUpperCase() : "MQTT");
        if (!SUPPORTED_PROTOCOLS.contains(protocol)) {
            throw BusinessException.badRequest("设备协议仅支持 MQTT / HTTP / TCP");
        }
        return protocol;
    }
}
