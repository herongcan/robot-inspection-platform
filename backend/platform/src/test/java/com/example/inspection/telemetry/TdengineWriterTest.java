package com.example.inspection.telemetry;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

class TdengineWriterTest {

    @Test
    void batchInsertGroupsRowsByRobot() {
        TdengineClient client = mock(TdengineClient.class);
        TdengineWriter writer = new TdengineWriter(client);
        writer.insertBatch(List.of(
                message(1L, "RBT-001", 80, 1000L),
                message(1L, "RBT-001", 81, 2000L),
                message(2L, "RBT-002", 70, 1500L)));

        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        verify(client, times(2)).executeSql(sqlCaptor.capture());
        List<String> sqls = sqlCaptor.getAllValues();
        String robot1Sql = sqls.stream().filter(sql -> sql.contains("robot_telemetry_1")).findFirst().orElseThrow();
        String robot2Sql = sqls.stream().filter(sql -> sql.contains("robot_telemetry_2")).findFirst().orElseThrow();
        assertEquals(2, robot1Sql.split("\\),\\(").length);
        assertTrue(robot1Sql.contains("(1000, 80,"));
        assertTrue(robot1Sql.contains("(2000, 81,"));
        assertFalse(robot1Sql.contains("1500"));
        assertTrue(robot2Sql.contains("(1500, 70,"));
        assertTrue(robot2Sql.contains("RBT-002"));
    }

    @Test
    void singleInsertUsesSameBatchPath() {
        TdengineClient client = mock(TdengineClient.class);
        TdengineWriter writer = new TdengineWriter(client);
        writer.insert(message(3L, "RBT'003", 50, 1000L));
        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        verify(client).executeSql(sqlCaptor.capture());
        assertTrue(sqlCaptor.getValue().contains("RBT003"));
        assertTrue(sqlCaptor.getValue().contains("VALUES (1000, 50,"));
    }

    private TelemetryMessage message(Long robotId, String code, int battery, long tsMillis) {
        return new TelemetryMessage(robotId, code, "robot-" + robotId, battery, 10.5, 20.5,
                "ONLINE", null, tsMillis);
    }
}
