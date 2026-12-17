package com.example.inspection.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "app.jwt")
public class JwtProperties {

    /** JWT 签名密钥 */
    private String secret;
    /** JWT 有效期（小时） */
    private long expireHours = 8;
}
