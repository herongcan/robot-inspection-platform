package com.example.inspection.telemetry;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Ensures the TDengine database/super table exist (idempotent). In Docker
 * Compose the backend might start before taosAdapter is ready, so failed
 * attempts are retried in the background without blocking startup.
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
            log.info("TDengine schema is ready");
        } catch (Exception e) {
            if (!warned) {
                warned = true;
                log.warn("TDengine schema not ready yet (will retry): {}", e.getMessage());
            } else {
                log.debug("TDengine schema retry failed: {}", e.getMessage());
            }
        }
    }
}
