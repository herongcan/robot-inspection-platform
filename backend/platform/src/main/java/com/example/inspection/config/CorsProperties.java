package com.example.inspection.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

@Data
@ConfigurationProperties(prefix = "app.cors")
public class CorsProperties {

    /** 允许跨域访问的前端来源列表 */
    private List<String> allowedOrigins = List.of("http://localhost:5173");
}
