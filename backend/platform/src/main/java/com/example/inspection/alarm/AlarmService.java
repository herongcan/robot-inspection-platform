package com.example.inspection.alarm;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.inspection.alarm.dto.AlarmDetailVO;
import com.example.inspection.alarm.dto.AlarmHandleVO;
import com.example.inspection.alarm.dto.AlarmVO;
import com.example.inspection.alarm.engine.AlarmDecision;
import com.example.inspection.alarm.engine.AlarmEvaluation;
import com.example.inspection.alarm.entity.Alarm;
import com.example.inspection.alarm.entity.AlarmHandle;
import com.example.inspection.alarm.mapper.AlarmHandleMapper;
import com.example.inspection.alarm.mapper.AlarmMapper;
import com.example.inspection.common.BusinessException;
import com.example.inspection.common.PageResult;
import com.example.inspection.common.enums.AlarmStatus;
import com.example.inspection.common.enums.HandleAction;
import com.example.inspection.events.EventPublisher;
import com.example.inspection.rbac.entity.SysUser;
import com.example.inspection.rbac.mapper.SysUserMapper;
import com.example.inspection.result.entity.InspectionImage;
import com.example.inspection.result.mapper.InspectionImageMapper;
import com.example.inspection.robot.entity.Robot;
import com.example.inspection.robot.mapper.RobotMapper;
import com.example.inspection.security.LoginUser;
import com.example.inspection.task.entity.InspectionTask;
import com.example.inspection.task.entity.TaskResult;
import com.example.inspection.task.mapper.InspectionTaskMapper;
import com.example.inspection.task.mapper.TaskResultMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class AlarmService {

    private static final DateTimeFormatter NO_FORMAT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final AlarmMapper alarmMapper;
    private final AlarmHandleMapper handleMapper;
    private final RobotMapper robotMapper;
    private final InspectionTaskMapper taskMapper;
    private final TaskResultMapper resultMapper;
    private final InspectionImageMapper imageMapper;
    private final SysUserMapper userMapper;
    private final EventPublisher eventPublisher;

    @Value("${app.image.url-prefix:/files/images}")
    private String imageUrlPrefix;

    /**
     * 由结果处理流水线在其事务内部调用。
     */
    @Transactional
    public boolean handleResult(InspectionTask task, Long robotId, TaskResult result,
                                BigDecimal readingValue, AlarmDecision decision) {
        if (!decision.abnormal()) {
            recoverActiveAlarms(robotId, result.getPointId());
            return false;
        }
        AlarmEvaluation evaluation = decision.evaluation();
        LocalDateTime now = LocalDateTime.now();
        String ruleKey = decision.ruleKey() == null ? "THRESHOLD" : decision.ruleKey();
        String activeKey = robotId + ":" + result.getPointId() + ":" + ruleKey;
        Alarm active = alarmMapper.selectOne(new LambdaQueryWrapper<Alarm>()
                .eq(Alarm::getActiveKey, activeKey)
                .last("LIMIT 1"));
        if (active != null) {
            bumpActiveAlarm(active, evaluation, now);
            log.info("活跃告警 {} 已合并：robot={} point={} rule={} 发生次数",
                    active.getAlarmNo(), robotId, result.getPointId(), ruleKey);
            return false;
        }
        Alarm alarm = new Alarm();
        alarm.setAlarmNo(generateAlarmNo());
        alarm.setAlarmLevel(evaluation.level().name());
        alarm.setTitle(evaluation.title());
        alarm.setDescription(evaluation.description());
        alarm.setRobotId(robotId);
        alarm.setTaskId(task.getId());
        alarm.setPointId(result.getPointId());
        alarm.setResultId(result.getId());
        alarm.setStatus(AlarmStatus.OPEN.name());
        alarm.setRuleId(decision.ruleId());
        alarm.setRuleKey(ruleKey);
        alarm.setActiveKey(activeKey);
        alarm.setOccurrenceCount(1);
        alarm.setFirstOccurredAt(now);
        alarm.setLastOccurredAt(now);
        alarm.setCreatedAt(now);
        alarm.setUpdatedAt(now);
        try {
            alarmMapper.insert(alarm);
        } catch (DuplicateKeyException e) {
            Alarm concurrent = alarmMapper.selectOne(new LambdaQueryWrapper<Alarm>()
                    .eq(Alarm::getActiveKey, activeKey)
                    .last("LIMIT 1"));
            if (concurrent == null) {
                throw e;
            }
            bumpActiveAlarm(concurrent, evaluation, now);
            return false;
        }
        Map<String, Object> event = new LinkedHashMap<>();
        event.put("alarmId", alarm.getId());
        event.put("alarmNo", alarm.getAlarmNo());
        event.put("alarmLevel", alarm.getAlarmLevel());
        event.put("title", alarm.getTitle());
        event.put("ruleKey", ruleKey);
        event.put("status", alarm.getStatus());
        event.put("createdAt", now.format(TIME_FORMAT));
        eventPublisher.publishAfterCommit("alarm.created", event);
        return true;
    }

    private void bumpActiveAlarm(Alarm active, AlarmEvaluation evaluation, LocalDateTime now) {
        alarmMapper.update(null, new LambdaUpdateWrapper<Alarm>()
                .eq(Alarm::getId, active.getId())
                .setSql("occurrence_count = occurrence_count + 1")
                .set(Alarm::getLastOccurredAt, now)
                .set(Alarm::getAlarmLevel, evaluation.level().name())
                .set(Alarm::getTitle, evaluation.title())
                .set(Alarm::getDescription, evaluation.description())
                .set(Alarm::getUpdatedAt, now));
    }

    private void recoverActiveAlarms(Long robotId, Long pointId) {
        LocalDateTime now = LocalDateTime.now();
        int updated = alarmMapper.update(null, new LambdaUpdateWrapper<Alarm>()
                .eq(Alarm::getRobotId, robotId)
                .eq(Alarm::getPointId, pointId)
                .isNotNull(Alarm::getActiveKey)
                .in(Alarm::getStatus, AlarmStatus.OPEN.name(), AlarmStatus.ACKNOWLEDGED.name())
                .set(Alarm::getStatus, AlarmStatus.RECOVERED.name())
                .set(Alarm::getRecoveredAt, now)
                .set(Alarm::getActiveKey, null)
                .set(Alarm::getUpdatedAt, now));
        if (updated > 0) {
            Map<String, Object> event = new LinkedHashMap<>();
            event.put("robotId", robotId);
            event.put("pointId", pointId);
            event.put("recoveredCount", updated);
            event.put("recoveredAt", now.format(TIME_FORMAT));
            eventPublisher.publishAfterCommit("alarm.recovered", event);
            log.info("已自动恢复 {} 条活跃告警 robot={} point={}", updated, robotId, pointId);
        }
    }

    public PageResult<AlarmVO> list(long page, long size, String status, String level,
                                    Long robotId, Long pointId, Long taskId, String keyword,
                                    LocalDate dateFrom, LocalDate dateTo) {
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
            List<TaskResult> matchedResults = resultMapper.selectList(new LambdaQueryWrapper<TaskResult>()
                    .select(TaskResult::getId)
                    .like(TaskResult::getPointName, keyword));
            List<Long> resultIds = matchedResults.stream().map(TaskResult::getId).toList();
            wrapper.and(w -> {
                w.like(Alarm::getAlarmNo, keyword).or().like(Alarm::getTitle, keyword);
                if (!resultIds.isEmpty()) {
                    w.or().in(Alarm::getResultId, resultIds);
                }
            });
        }
        wrapper.orderByDesc(Alarm::getCreatedAt);
        Page<Alarm> result = alarmMapper.selectPage(
                new Page<>(Math.max(1, page), Math.min(100, Math.max(1, size))), wrapper);
        return PageResult.of(toVOs(result.getRecords()), result.getTotal(), result.getCurrent(), result.getSize());
    }

    public AlarmDetailVO getDetail(Long id) {
        Alarm alarm = requireAlarm(id);
        AlarmVO base = toVOs(List.of(alarm)).get(0);
        AlarmDetailVO detail = new AlarmDetailVO();
        BeanUtils.copyProperties(base, detail);

        TaskResult result = resultMapper.selectById(alarm.getResultId());
        if (result != null) {
            detail.setNormalMin(result.getNormalMin());
            detail.setNormalMax(result.getNormalMax());
            detail.setCriticalMin(result.getCriticalMin());
            detail.setCriticalMax(result.getCriticalMax());
            List<InspectionImage> images = imageMapper.selectList(new LambdaQueryWrapper<InspectionImage>()
                    .eq(InspectionImage::getResultId, result.getId())
                    .orderByAsc(InspectionImage::getCapturedAt));
            if (!images.isEmpty()) {
                detail.setImageUrl(imageUrl(images.get(0).getFilePath()));
            }
        }
        detail.setHandles(handleMapper.selectList(new LambdaQueryWrapper<AlarmHandle>()
                        .eq(AlarmHandle::getAlarmId, id)
                        .orderByAsc(AlarmHandle::getCreatedAt)
                        .orderByAsc(AlarmHandle::getId))
                .stream()
                .map(handle -> new AlarmHandleVO(handle.getId(), handle.getAction(), handle.getOperatorId(),
                        handle.getOperatorName(), handle.getComment(), handle.getCreatedAt()))
                .toList());
        return detail;
    }

    @Transactional
    public AlarmDetailVO acknowledge(Long id, String comment, LoginUser user) {
        Alarm alarm = requireAlarm(id);
        if (!AlarmStatus.OPEN.name().equals(alarm.getStatus())) {
            throw BusinessException.conflict("告警当前状态不可确认");
        }
        LocalDateTime now = LocalDateTime.now();
        int updated = alarmMapper.update(null, new LambdaUpdateWrapper<Alarm>()
                .eq(Alarm::getId, id)
                .eq(Alarm::getStatus, AlarmStatus.OPEN.name())
                .set(Alarm::getStatus, AlarmStatus.ACKNOWLEDGED.name())
                .set(Alarm::getAcknowledgedBy, user.getId())
                .set(Alarm::getAcknowledgedAt, now));
        if (updated == 0) {
            throw BusinessException.conflict("告警当前状态不可确认");
        }
        addHandle(alarm, HandleAction.ACKNOWLEDGE, user,
                StringUtils.hasText(comment) ? comment.trim() : null, now);
        return getDetail(id);
    }

    @Transactional
    public AlarmDetailVO addComment(Long id, String comment, LoginUser user) {
        Alarm alarm = requireAlarm(id);
        if (AlarmStatus.CLOSED.name().equals(alarm.getStatus())
                || AlarmStatus.RECOVERED.name().equals(alarm.getStatus())) {
            throw BusinessException.conflict("告警已关闭或恢复，不可添加备注");
        }
        addHandle(alarm, HandleAction.COMMENT, user, comment.trim(), LocalDateTime.now());
        return getDetail(id);
    }

    @Transactional
    public AlarmDetailVO close(Long id, String comment, LoginUser user) {
        Alarm alarm = requireAlarm(id);
        if (AlarmStatus.OPEN.name().equals(alarm.getStatus())) {
            throw BusinessException.conflict("请先确认告警后再关闭");
        }
        if (AlarmStatus.RECOVERED.name().equals(alarm.getStatus())) {
            throw BusinessException.conflict("告警已自动恢复，无需关闭");
        }
        if (!AlarmStatus.ACKNOWLEDGED.name().equals(alarm.getStatus())) {
            throw BusinessException.conflict("告警已关闭");
        }
        LocalDateTime now = LocalDateTime.now();
        int updated = alarmMapper.update(null, new LambdaUpdateWrapper<Alarm>()
                .eq(Alarm::getId, id)
                .eq(Alarm::getStatus, AlarmStatus.ACKNOWLEDGED.name())
                .set(Alarm::getStatus, AlarmStatus.CLOSED.name())
                .set(Alarm::getClosedBy, user.getId())
                .set(Alarm::getClosedAt, now)
                .set(Alarm::getActiveKey, null));
        if (updated == 0) {
            throw BusinessException.conflict("告警状态已变化，请刷新后重试");
        }
        addHandle(alarm, HandleAction.CLOSE, user, comment.trim(), now);
        return getDetail(id);
    }

    private void addHandle(Alarm alarm, HandleAction action, LoginUser user, String comment, LocalDateTime now) {
        AlarmHandle handle = new AlarmHandle();
        handle.setAlarmId(alarm.getId());
        handle.setAction(action.name());
        handle.setOperatorId(user.getId());
        handle.setOperatorName(user.getDisplayName());
        handle.setComment(comment);
        handle.setCreatedAt(now);
        handle.setUpdatedAt(now);
        handleMapper.insert(handle);
    }

    private List<AlarmVO> toVOs(List<Alarm> alarms) {
        if (alarms.isEmpty()) {
            return List.of();
        }
        Map<Long, Robot> robots = byIds(alarms.stream().map(Alarm::getRobotId).toList(),
                robotMapper::selectBatchIds, Robot::getId);
        Map<Long, InspectionTask> tasks = byIds(alarms.stream().map(Alarm::getTaskId).toList(),
                taskMapper::selectBatchIds, InspectionTask::getId);
        Map<Long, TaskResult> results = byIds(alarms.stream().map(Alarm::getResultId).toList(),
                resultMapper::selectBatchIds, TaskResult::getId);
        Set<Long> userIds = alarms.stream()
                .flatMap(alarm -> java.util.stream.Stream.of(alarm.getAcknowledgedBy(), alarm.getClosedBy()))
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, SysUser> users = userIds.isEmpty() ? Collections.emptyMap()
                : userMapper.selectBatchIds(userIds).stream()
                .collect(Collectors.toMap(SysUser::getId, Function.identity()));

        List<AlarmVO> list = new ArrayList<>();
        for (Alarm alarm : alarms) {
            AlarmVO vo = new AlarmVO();
            BeanUtils.copyProperties(alarm, vo);
            Robot robot = robots.get(alarm.getRobotId());
            InspectionTask task = tasks.get(alarm.getTaskId());
            TaskResult result = results.get(alarm.getResultId());
            SysUser ackUser = alarm.getAcknowledgedBy() == null ? null : users.get(alarm.getAcknowledgedBy());
            SysUser closeUser = alarm.getClosedBy() == null ? null : users.get(alarm.getClosedBy());
            vo.setRobotName(robot == null ? null : robot.getName());
            vo.setTaskNo(task == null ? null : task.getTaskNo());
            if (result != null) {
                vo.setPointName(result.getPointName());
                vo.setReadingValue(result.getReadingValue());
                vo.setUnit(result.getUnit());
            }
            vo.setAcknowledgedByName(ackUser == null ? null : ackUser.getDisplayName());
            vo.setClosedByName(closeUser == null ? null : closeUser.getDisplayName());
            list.add(vo);
        }
        return list;
    }

    private <T> Map<Long, T> byIds(List<Long> ids, Function<List<Long>, List<T>> loader, Function<T, Long> idGetter) {
        List<Long> distinct = ids.stream().filter(Objects::nonNull).distinct().toList();
        if (distinct.isEmpty()) {
            return Collections.emptyMap();
        }
        return loader.apply(distinct).stream().collect(Collectors.toMap(idGetter, Function.identity(), (a, b) -> a));
    }

    private Alarm requireAlarm(Long id) {
        Alarm alarm = alarmMapper.selectById(id);
        if (alarm == null) {
            throw BusinessException.notFound("告警不存在");
        }
        return alarm;
    }

    private String imageUrl(String filePath) {
        String prefix = imageUrlPrefix == null ? "/files/images" : imageUrlPrefix;
        if (prefix.endsWith("/")) {
            prefix = prefix.substring(0, prefix.length() - 1);
        }
        return prefix + "/" + (filePath == null ? "" : filePath.replaceAll("^/+", ""));
    }

    private String generateAlarmNo() {
        return "A" + LocalDateTime.now().format(NO_FORMAT)
                + String.format("%03d", ThreadLocalRandom.current().nextInt(0, 1000));
    }
}
