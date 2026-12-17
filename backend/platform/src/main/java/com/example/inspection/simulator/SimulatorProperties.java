package com.example.inspection.simulator;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "app.simulator")
public class SimulatorProperties {

    /** 是否启用内置模拟器（仅限开发/演示，生产环境应设为 false） */
    private boolean enabled = true;
    /** 设备侧 HTTP API 网关地址 */
    private String gatewayBaseUrl = "http://localhost:8080";
    /** 设备侧 TCP 通道主机地址 */
    private String tcpHost = "localhost";
    /** 设备侧 TCP 通道端口 */
    private int tcpPort = 19000;
    /** 模拟器调度间隔（毫秒） */
    private long tickMs = 1000;
    /** 心跳上报间隔（秒） */
    private int heartbeatSeconds = 5;
    /** 任务轮询间隔（秒） */
    private int taskPollSeconds = 2;
    /** 随机数种子；为空时使用系统默认随机源 */
    private Long randomSeed;
}
