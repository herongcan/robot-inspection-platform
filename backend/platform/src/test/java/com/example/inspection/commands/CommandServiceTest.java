package com.example.inspection.commands;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.example.inspection.commands.entity.DeviceCommand;
import com.example.inspection.commands.mapper.DeviceCommandMapper;
import com.example.inspection.common.enums.CommandStatus;
import com.example.inspection.events.EventPublisher;
import com.example.inspection.gateway.protocol.DeviceAdapterRegistry;
import com.example.inspection.rbac.mapper.SysUserMapper;
import com.example.inspection.robot.mapper.RobotMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeAll;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CommandServiceTest {

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), DeviceCommand.class);
    }

    @Test
    void timedOutCommandIsMarkedFailedAndEventPublished() {
        DeviceCommandMapper commandMapper = mock(DeviceCommandMapper.class);
        RobotMapper robotMapper = mock(RobotMapper.class);
        SysUserMapper userMapper = mock(SysUserMapper.class);
        DeviceAdapterRegistry adapterRegistry = mock(DeviceAdapterRegistry.class);
        EventPublisher eventPublisher = mock(EventPublisher.class);
        CommandService service = new CommandService(commandMapper, robotMapper, userMapper, adapterRegistry, eventPublisher);
        ReflectionTestUtils.setField(service, "commandTimeoutSeconds", 30L);

        DeviceCommand pending = new DeviceCommand();
        pending.setId(7L);
        pending.setCommandNo("C1");
        pending.setRobotId(1L);
        pending.setType("START_CHARGE");
        pending.setStatus(CommandStatus.SENT.name());
        pending.setCreatedAt(LocalDateTime.now().minusMinutes(1));
        when(commandMapper.selectList(any())).thenReturn(List.of(pending));
        when(commandMapper.update(isNull(), any(LambdaUpdateWrapper.class))).thenReturn(1);

        DeviceCommand failed = new DeviceCommand();
        failed.setId(7L);
        failed.setCommandNo("C1");
        failed.setRobotId(1L);
        failed.setStatus(CommandStatus.FAILED.name());
        failed.setResultMessage("指令超时未确认");
        when(commandMapper.selectById(7L)).thenReturn(failed);

        service.failTimedOutCommands();

        verify(commandMapper).update(isNull(), any(LambdaUpdateWrapper.class));
        @SuppressWarnings("unchecked")
        org.mockito.ArgumentCaptor<Map<String, Object>> captor =
                org.mockito.ArgumentCaptor.forClass(Map.class);
        verify(eventPublisher).publishAfterCommit(eq("command.status"), captor.capture());
        org.junit.jupiter.api.Assertions.assertEquals("FAILED", captor.getValue().get("status"));
        org.junit.jupiter.api.Assertions.assertEquals("指令超时未确认", captor.getValue().get("resultMessage"));
    }
}
