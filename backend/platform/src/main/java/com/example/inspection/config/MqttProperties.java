package com.example.inspection.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "app.mqtt")
public class MqttProperties {

    /** MQTT Broker 地址 */
    private String brokerUrl = "tcp://localhost:1883";
    /** 平台侧 MQTT 客户端 ID 前缀 */
    private String clientIdPrefix = "rip-platform";
    /** MQTT 主题前缀 */
    private String topicPrefix = "rip";
}
