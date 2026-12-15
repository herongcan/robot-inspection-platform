package com.example.inspection.telemetry;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class TdengineWriter {

    private final TdengineClient tdengineClient;

    public void insert(TelemetryMessage message) {
        String code = message.robotCode() == null ? "" : message.robotCode().replace("'", "");
        String status = message.status() == null ? "" : message.status().replace("'", "");
        String taskId = message.taskId() == null ? "NULL" : String.valueOf(message.taskId());
        // Epoch milliseconds avoids any dependency on the TDengine server time zone.
        String sql = "INSERT INTO rip_telemetry.robot_telemetry_" + message.robotId()
                + " USING rip_telemetry.stb_robot_telemetry TAGS (" + message.robotId() + ", '" + code + "') VALUES ("
                + message.tsMillis() + ", " + message.battery() + ", " + message.positionX() + ", " + message.positionY()
                + ", '" + status + "', " + taskId + ")";
        tdengineClient.executeSql(sql);
    }
}
