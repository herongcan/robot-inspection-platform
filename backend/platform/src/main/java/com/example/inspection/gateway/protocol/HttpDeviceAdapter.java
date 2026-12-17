package com.example.inspection.gateway.protocol;

import com.example.inspection.commands.entity.DeviceCommand;
import com.example.inspection.robot.entity.Robot;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * HTTP 适配器：指令下发为拉取式。指令持久化为 SENT 状态，设备通过
 * {@code GET /api/device/commands/next} 获取，再通过
 * {@code POST /api/device/commands/{id}/ack} 回执。
 */
@Slf4j
@Component
public class HttpDeviceAdapter implements DeviceProtocolAdapter {

    @Override
    public String protocol() {
        return "HTTP";
    }

    @Override
    public void sendCommand(Robot robot, DeviceCommand command) {
        log.debug("HTTP 协议指令已入队等待轮询 robot={} commandId={}",
                robot.getCode(), command.getId());
    }
}
