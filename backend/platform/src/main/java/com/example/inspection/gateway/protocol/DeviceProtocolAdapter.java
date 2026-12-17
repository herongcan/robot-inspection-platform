package com.example.inspection.gateway.protocol;

import com.example.inspection.commands.entity.DeviceCommand;
import com.example.inspection.robot.entity.Robot;

/**
 * 服务端设备协议适配器（策略模式）。
 *
 * <p>各厂商协议在传输方式与报文格式上不同，但平台要求每个适配器提供一致的能力：
 * 接收心跳/指令 ACK、下发设备指令。适配器注册在 {@link DeviceAdapterRegistry}，
 * 并按 {@code robot.protocol} 选择。</p>
 */
public interface DeviceProtocolAdapter {

    /** 协议编码，如 MQTT / HTTP / TCP。 */
    String protocol();

    /** 若适配器持有独立服务端传输通道，则启动其协议监听器。 */
    default void start() {
    }

    default void stop() {
    }

    /**
     * 按适配器对应的传输语义下发指令。HTTP 采用拉取/轮询模型（设备主动获取指令），
     * 因此其实现只做入队/记录；MQTT 与 TCP 则立即推送。
     */
    void sendCommand(Robot robot, DeviceCommand command);
}
