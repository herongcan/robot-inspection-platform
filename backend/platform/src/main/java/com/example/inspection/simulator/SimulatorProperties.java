package com.example.inspection.simulator;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "app.simulator")
public class SimulatorProperties {

    private boolean enabled = true;
    private String gatewayBaseUrl = "http://localhost:8080";
    private String heartbeatTransport = "mqtt";
    private long tickMs = 1000;
    private int heartbeatSeconds = 5;
    private int taskPollSeconds = 2;
    private Long randomSeed;
}
