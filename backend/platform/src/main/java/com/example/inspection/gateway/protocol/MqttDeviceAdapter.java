package com.example.inspection.gateway.protocol;

import com.example.inspection.commands.entity.DeviceCommand;
import com.example.inspection.gateway.mqtt.MqttCommandPublisher;
import com.example.inspection.robot.entity.Robot;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * MQTT 适配器：入站心跳/指令 ACK 由 {@code MqttInboundListener} 处理；
 * 指令下发委托给平台侧 MQTT 发布器。
 */
@Component
@RequiredArgsConstructor
public class MqttDeviceAdapter implements DeviceProtocolAdapter {

    private final MqttCommandPublisher mqttCommandPublisher;

    @Override
    public String protocol() {
        return "MQTT";
    }

    @Override
    public void sendCommand(Robot robot, DeviceCommand command) {
        mqttCommandPublisher.publishCommand(robot, command);
    }
}
