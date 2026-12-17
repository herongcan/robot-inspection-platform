package com.example.inspection.telemetry;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class TdengineWriter {

    private final TdengineClient tdengineClient;

    public void insert(TelemetryMessage message) {
        insertBatch(List.of(message));
    }

    /**
     * 按机器人子表分组的多行 INSERT：每批每条机器人只执行一次 SQL，
     * 而不是每条消息一次 HTTP 往返。
     */
    public void insertBatch(List<TelemetryMessage> messages) {
        if (messages == null || messages.isEmpty()) {
            return;
        }
        Map<Long, List<TelemetryMessage>> byRobot = new LinkedHashMap<>();
        for (TelemetryMessage message : messages) {
            if (message == null || message.robotId() == null) {
                continue;
            }
            byRobot.computeIfAbsent(message.robotId(), key -> new ArrayList<>()).add(message);
        }
        for (Map.Entry<Long, List<TelemetryMessage>> entry : byRobot.entrySet()) {
            Long robotId = entry.getKey();
            List<TelemetryMessage> group = entry.getValue();
            TelemetryMessage first = group.get(0);
            String code = sanitize(first.robotCode());
            StringBuilder sql = new StringBuilder("INSERT INTO rip_telemetry.robot_telemetry_")
                    .append(robotId)
                    .append(" USING rip_telemetry.stb_robot_telemetry TAGS (")
                    .append(robotId).append(", '").append(code).append("') VALUES ");
            for (int i = 0; i < group.size(); i++) {
                if (i > 0) {
                    sql.append(',');
                }
                TelemetryMessage message = group.get(i);
                String status = sanitize(message.status());
                String taskId = message.taskId() == null ? "NULL" : String.valueOf(message.taskId());
                sql.append('(').append(message.tsMillis()).append(", ")
                        .append(message.battery()).append(", ")
                        .append(message.positionX()).append(", ")
                        .append(message.positionY()).append(", '")
                        .append(status).append("', ").append(taskId).append(')');
            }
            tdengineClient.executeSql(sql.toString());
        }
    }

    private String sanitize(String value) {
        return value == null ? "" : value.replace("'", "");
    }
}
