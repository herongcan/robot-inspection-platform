package com.example.inspection.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "app.tdengine")
public class TdengineProperties {

    /** TDengine REST 接口地址（taosAdapter） */
    private String url = "http://localhost:6041";
    /** TDengine 用户名 */
    private String username = "root";
    /** TDengine 密码 */
    private String password = "taosdata";
}
