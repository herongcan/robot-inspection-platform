package com.example.inspection.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "app.tdengine")
public class TdengineProperties {

    private String url = "http://localhost:6041";
    private String username = "root";
    private String password = "taosdata";
}
