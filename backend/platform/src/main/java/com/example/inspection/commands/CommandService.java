package com.example.inspection.commands;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.inspection.commands.dto.CommandVO;
import com.example.inspection.commands.dto.CreateCommandRequest;
import com.example.inspection.commands.entity.DeviceCommand;
import com.example.inspection.commands.mapper.DeviceCommandMapper;
import com.example.inspection.common.BusinessException;
import com.example.inspection.common.PageResult;
import com.example.inspection.common.enums.CommandStatus;
import com.example.inspection.common.enums.CommandType;
import com.example.inspection.common.enums.RobotStatus;
import com.example.inspection.events.EventPublisher;
import com.example.inspection.gateway.protocol.DeviceAdapterRegistry;
import com.example.inspection.gateway.protocol.DeviceProtocolAdapter;
import com.example.inspection.rbac.entity.SysUser;
import com.example.inspection.rbac.mapper.SysUserMapper;
import com.example.inspection.robot.entity.Robot;
import com.example.inspection.robot.mapper.RobotMapper;
import com.example.inspection.security.LoginUser;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class CommandService {

    private static final DateTimeFormatter NO_FORMAT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final DeviceCommandMapper commandMapper;
    private final RobotMapper robotMapper;
    private final SysUserMapper userMapper;
    private final DeviceAdapterRegistry adapterRegistry;
    private final EventPublisher eventPublisher;

    @Value("${app.scheduler.command-timeout-seconds:30}")
    private long commandTimeoutSeconds;

    /**
     * 故意不加 @Transactional：协议适配器发送失败时，需要先将指令状态持久化为 FAILED，
     * 再向调用方返回 503。
     */
    public CommandVO create(Long robotId, CreateCommandRequest request, LoginUser user) {
        CommandType type;
        try {
            type = CommandType.valueOf(request.type());
        } catch (IllegalArgumentException e) {
            throw BusinessException.badRequest("指令类型不合法，仅支持 START_CHARGE / STOP_CHARGE");
        }
        Robot robot = robotMapper.selectById(robotId);
        if (robot == null) {
            throw BusinessException.notFound("机器人不存在");
        }
        if (robot.getEnabled() == null || robot.getEnabled() != 1) {
            throw BusinessException.conflict("机器人已停用");
        }
        if (RobotStatus.OFFLINE.name().equals(robot.getStatus())) {
            throw BusinessException.conflict("机器人当前离线，无法下发指令");
        }
        DeviceCommand command = new DeviceCommand();
        command.setCommandNo(generateCommandNo());
        command.setRobotId(robotId);
        command.setType(type.name());
        command.setParams(StringUtils.hasText(request.params()) ? request.params() : null);
        command.setStatus(CommandStatus.PENDING.name());
        command.setCreatedBy(user.getId());
        commandMapper.insert(command);

        String protocol = robot.getProtocol() == null ? "MQTT" : robot.getProtocol();
        try {
            DeviceProtocolAdapter adapter = adapterRegistry.get(protocol);
            adapter.sendCommand(robot, command);
        } catch (Exception e) {
            DeviceCommand failed = new DeviceCommand();
            failed.setId(command.getId());
            failed.setStatus(CommandStatus.FAILED.name());
            failed.setResultMessage(protocol + " 协议发送失败");
            commandMapper.updateById(failed);
            throw BusinessException.unavailable(protocol + " 协议指令发送失败，指令已标记失败");
        }
        DeviceCommand sent = new DeviceCommand();
        sent.setId(command.getId());
        sent.setStatus(CommandStatus.SENT.name());
        sent.setSentAt(LocalDateTime.now());
        commandMapper.updateById(sent);
        publishCommandStatus(command.getId(), command.getCommandNo(), command.getRobotId(),
                CommandStatus.SENT.name(), null);
        return getVO(command.getId());
    }

    /**
     * 拉取式 HTTP 协议：返回该 HTTP 机器人最早一条 SENT 状态的指令（无则返回 null）。
     * 其他协议为推送式，不会走这里。
     */
    public Map<String, Object> nextHttpCommand(Robot robot) {
        if (!"HTTP".equalsIgnoreCase(robot.getProtocol())) {
            return null;
        }
        DeviceCommand command = commandMapper.selectOne(new LambdaQueryWrapper<DeviceCommand>()
                .eq(DeviceCommand::getRobotId, robot.getId())
                .eq(DeviceCommand::getStatus, CommandStatus.SENT.name())
                .orderByAsc(DeviceCommand::getId)
                .last("LIMIT 1"));
        if (command == null) {
            return null;
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("commandId", command.getId());
        payload.put("commandNo", command.getCommandNo());
        payload.put("type", command.getType());
        payload.put("params", command.getParams());
        Map<String, Object> envelope = new LinkedHashMap<>();
        envelope.put("command", payload);
        return envelope;
    }

    public PageResult<CommandVO> list(Long robotId, long page, long size, String status) {
        if (robotMapper.selectById(robotId) == null) {
            throw BusinessException.notFound("机器人不存在");
        }
        LambdaQueryWrapper<DeviceCommand> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(DeviceCommand::getRobotId, robotId);
        if (StringUtils.hasText(status)) {
            wrapper.eq(DeviceCommand::getStatus, status);
        }
        wrapper.orderByDesc(DeviceCommand::getCreatedAt);
        Page<DeviceCommand> result = commandMapper.selectPage(
                new Page<>(Math.max(1, page), Math.min(100, Math.max(1, size))), wrapper);
        Robot robot = robotMapper.selectById(robotId);
        Map<Long, SysUser> users = result.getRecords().stream()
                .map(DeviceCommand::getCreatedBy).filter(Objects::nonNull).distinct().toList().isEmpty()
                ? Map.of()
                : userMapper.selectBatchIds(result.getRecords().stream()
                        .map(DeviceCommand::getCreatedBy).filter(Objects::nonNull).distinct().toList())
                .stream().collect(Collectors.toMap(SysUser::getId, Function.identity()));
        List<CommandVO> list = result.getRecords().stream().map(command -> {
            CommandVO vo = new CommandVO();
            BeanUtils.copyProperties(command, vo);
            vo.setRobotName(robot == null ? null : robot.getName());
            SysUser creator = users.get(command.getCreatedBy());
            vo.setCreatedByName(creator == null ? null : creator.getDisplayName());
            return vo;
        }).toList();
        return PageResult.of(list, result.getTotal(), result.getCurrent(), result.getSize());
    }

    /**
     * 由各设备协议适配器在完成机器人鉴权后调用。
     */
    public void handleAck(Robot robot, long commandId, String status, String message) {
        if (!CommandStatus.ACKED.name().equals(status) && !CommandStatus.FAILED.name().equals(status)) {
            log.warn("指令 ACK 被拒绝 robot={} commandId={}：非法状态 {}", robot.getCode(), commandId, status);
            return;
        }
        DeviceCommand command = commandMapper.selectById(commandId);
        if (command == null || !robot.getId().equals(command.getRobotId())) {
            log.warn("指令 ACK 被拒绝 robot={} commandId={}：指令不存在或不属于该机器人",
                    robot.getCode(), commandId);
            return;
        }
        if (CommandStatus.ACKED.name().equals(command.getStatus())
                || CommandStatus.FAILED.name().equals(command.getStatus())) {
            log.debug("忽略指令 ACK（已是终态）commandId={}", commandId);
            return;
        }
        String trimmed = message == null ? null : (message.length() > 255 ? message.substring(0, 255) : message);
        int updated = commandMapper.update(null, new LambdaUpdateWrapper<DeviceCommand>()
                .eq(DeviceCommand::getId, commandId)
                .in(DeviceCommand::getStatus, CommandStatus.PENDING.name(), CommandStatus.SENT.name())
                .set(DeviceCommand::getStatus, status)
                .set(DeviceCommand::getResultMessage, trimmed)
                .set(DeviceCommand::getAckedAt, LocalDateTime.now()));
        if (updated > 0) {
            log.info("指令 {} 已确认 robot={} 状态={} 消息={}",
                    command.getCommandNo(), robot.getCode(), status, trimmed);
            publishCommandStatus(commandId, command.getCommandNo(), command.getRobotId(), status, trimmed);
        }
    }

    @Transactional
    public void failTimedOutCommands() {
        LocalDateTime threshold = LocalDateTime.now().minusSeconds(commandTimeoutSeconds);
        List<DeviceCommand> candidates = commandMapper.selectList(new LambdaQueryWrapper<DeviceCommand>()
                .in(DeviceCommand::getStatus, CommandStatus.PENDING.name(), CommandStatus.SENT.name())
                .le(DeviceCommand::getCreatedAt, threshold));
        if (candidates.isEmpty()) {
            return;
        }
        int updated = commandMapper.update(null, new LambdaUpdateWrapper<DeviceCommand>()
                .in(DeviceCommand::getStatus, CommandStatus.PENDING.name(), CommandStatus.SENT.name())
                .le(DeviceCommand::getCreatedAt, threshold)
                .set(DeviceCommand::getStatus, CommandStatus.FAILED.name())
                .set(DeviceCommand::getResultMessage, "指令超时未确认"));
        if (updated > 0) {
            log.info("将 {} 条超时的设备指令标记为失败", updated);
            for (DeviceCommand candidate : candidates) {
                DeviceCommand latest = commandMapper.selectById(candidate.getId());
                if (latest != null && CommandStatus.FAILED.name().equals(latest.getStatus())
                        && "指令超时未确认".equals(latest.getResultMessage())) {
                    Map<String, Object> event = new LinkedHashMap<>();
                    event.put("commandId", latest.getId());
                    event.put("commandNo", latest.getCommandNo());
                    event.put("robotId", latest.getRobotId());
                    event.put("status", latest.getStatus());
                    event.put("resultMessage", latest.getResultMessage());
                    eventPublisher.publishAfterCommit("command.status", event);
                }
            }
        }
    }

    private void publishCommandStatus(Long commandId, String commandNo, Long robotId, String status, String message) {
        Map<String, Object> event = new LinkedHashMap<>();
        event.put("commandId", commandId);
        event.put("commandNo", commandNo);
        event.put("robotId", robotId);
        event.put("status", status);
        event.put("resultMessage", message);
        eventPublisher.publish("command.status", event);
    }

    private CommandVO getVO(Long id) {
        DeviceCommand command = commandMapper.selectById(id);
        CommandVO vo = new CommandVO();
        BeanUtils.copyProperties(command, vo);
        Robot robot = robotMapper.selectById(command.getRobotId());
        vo.setRobotName(robot == null ? null : robot.getName());
        SysUser creator = userMapper.selectById(command.getCreatedBy());
        vo.setCreatedByName(creator == null ? null : creator.getDisplayName());
        return vo;
    }

    private String generateCommandNo() {
        return "C" + LocalDateTime.now().format(NO_FORMAT)
                + String.format("%03d", ThreadLocalRandom.current().nextInt(0, 1000));
    }
}
