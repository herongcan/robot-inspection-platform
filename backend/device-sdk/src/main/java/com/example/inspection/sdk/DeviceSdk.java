package com.example.inspection.sdk;

/**
 * SDK marker / version holder. The concrete {@code RobotDeviceClient} is
 * implemented in a later milestone (HTTP task/result/image channels + MQTT
 * heartbeat/command channels).
 */
public final class DeviceSdk {

    public static final String VERSION = "0.1.0";

    private DeviceSdk() {
    }
}
