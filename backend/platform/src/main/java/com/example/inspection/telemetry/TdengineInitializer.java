package com.example.inspection.telemetry;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 确保 TDengine 数据库与超级表已存在（幂等）。在 Docker Compose 中后端可能先于
 * taosAdapter 就绪而启动，因此失败会在后台重试，不阻塞应用启动。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TdengineInitializer implements ApplicationRunner {

    private final TdengineClient tdengineClient;
    private volatile boolean ready;
    private volatile boolean warned;

    @Override
    public void run(ApplicationArguments args) {
        ensureSchema();
    }

    @Scheduled(fixedDelay = 10000)
    public void retry() {
        if (!ready) {
            ensureSchema();
        }
    }

    private synchronized void ensureSchema() {
        if (ready) {
            return;
        }
        try {
            tdengineClient.executeSql("CREATE DATABASE IF NOT EXISTS rip_telemetry KEEP 30;");
            tdengineClient.executeSql("CREATE STABLE IF NOT EXISTS rip_telemetry.stb_robot_telemetry "
                    + "(ts TIMESTAMP, battery INT, position_x DOUBLE, position_y DOUBLE, status NCHAR(20), task_id BIGINT) "
                    + "TAGS (robot_id BIGINT, robot_code NCHAR(50));");
            ready = true;
            log.info("TDengine 表结构已就绪");
        } catch (Exception e) {
            if (!warned) {
                warned = true;
                log.warn("TDengine 表结构尚未就绪（将重试）：{}", e.getMessage());
            } else {
                log.debug("TDengine 表结构重试失败：{}", e.getMessage());
            }
        }
    }
}
