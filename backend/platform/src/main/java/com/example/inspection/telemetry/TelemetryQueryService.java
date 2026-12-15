package com.example.inspection.telemetry;

import com.example.inspection.common.BusinessException;
import com.example.inspection.robot.mapper.RobotMapper;
import com.example.inspection.telemetry.dto.TelemetryPointVO;
import com.example.inspection.telemetry.dto.TelemetrySeriesVO;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class TelemetryQueryService {

    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    private static final Set<String> INTERVALS = Set.of("1m", "5m", "1h");

    private final RobotMapper robotMapper;
    private final TdengineClient tdengineClient;

    public TelemetrySeriesVO query(Long robotId, LocalDateTime from, LocalDateTime to, String interval) {
        if (robotMapper.selectById(robotId) == null) {
            throw BusinessException.notFound("机器人不存在");
        }
        String normalizedInterval = interval == null || interval.isBlank() ? "1m" : interval;
        if (!INTERVALS.contains(normalizedInterval)) {
            throw BusinessException.badRequest("interval 仅支持 1m / 5m / 1h");
        }
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime end = to == null ? now : to;
        LocalDateTime start = from == null ? end.minusHours(1) : from;
        if (!start.isBefore(end)) {
            throw BusinessException.badRequest("时间范围不合法：from 必须早于 to");
        }
        if (Duration.between(start, end).toSeconds() > 7L * 24 * 3600) {
            throw BusinessException.badRequest("时间范围不能超过 7 天");
        }
        // Use epoch-millisecond bounds so the query does not depend on the TDengine server time zone.
        long fromMillis = start.atZone(ZONE).toInstant().toEpochMilli();
        long toMillis = end.atZone(ZONE).toInstant().toEpochMilli();
        String sql = "SELECT _wstart AS ts, AVG(battery) AS battery, AVG(position_x) AS position_x, "
                + "AVG(position_y) AS position_y FROM rip_telemetry.stb_robot_telemetry "
                + "WHERE robot_id = " + robotId + " AND ts >= " + fromMillis + " AND ts <= " + toMillis
                + " INTERVAL(" + normalizedInterval + ")";
        List<TelemetryPointVO> points = new ArrayList<>();
        try {
            JsonNode root = tdengineClient.executeSql(sql);
            for (JsonNode row : root.path("data")) {
                if (row.isArray() && row.size() >= 4) {
                    points.add(new TelemetryPointVO(normalizeTimestamp(row.get(0)),
                            row.get(1).asDouble(), row.get(2).asDouble(), row.get(3).asDouble()));
                }
            }
        } catch (Exception e) {
            log.warn("Telemetry query failed robot={}: {}", robotId, e.getMessage());
            throw BusinessException.unavailable("时序服务暂不可用");
        }
        return new TelemetrySeriesVO(robotId, normalizedInterval, start, end, points);
    }

    private String normalizeTimestamp(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        if (node.isNumber()) {
            return LocalDateTime.ofInstant(Instant.ofEpochMilli(node.asLong()), ZONE).format(FMT);
        }
        String text = node.asText();
        try {
            return OffsetDateTime.parse(text).atZoneSameInstant(ZONE).toLocalDateTime().format(FMT);
        } catch (Exception ignored) {
            // try local datetime formats below
        }
        try {
            return LocalDateTime.parse(text.replace(' ', 'T')).format(FMT);
        } catch (Exception ignored) {
            return text;
        }
    }
}
