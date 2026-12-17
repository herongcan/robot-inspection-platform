package com.example.inspection.sdk;

/**
 * SDK 版本信息与标记类。具体的设备客户端实现见 {@code RobotDeviceClient}
 * （HTTP 负责任务/结果/图片通道，MQTT 负责心跳/指令通道）。
 */
public final class DeviceSdk {

    public static final String VERSION = "0.1.0";

    private DeviceSdk() {
    }
}
