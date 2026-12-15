package com.example.inspection.dashboard;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.inspection.alarm.entity.Alarm;
import com.example.inspection.alarm.mapper.AlarmMapper;
import com.example.inspection.common.BusinessException;
import com.example.inspection.common.enums.AlarmLevel;
import com.example.inspection.common.enums.AlarmStatus;
import com.example.inspection.common.enums.RobotStatus;
import com.example.inspection.common.enums.TaskStatus;
import com.example.inspection.dashboard.dto.AlarmTrendPoint;
import com.example.inspection.dashboard.dto.DashboardOverviewVO;
import com.example.inspection.dashboard.dto.TaskTrendPoint;
import com.example.inspection.robot.entity.Robot;
import com.example.inspection.robot.mapper.RobotMapper;
import com.example.inspection.task.entity.InspectionTask;
import com.example.inspection.task.mapper.InspectionTaskMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class DashboardService {

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private final RobotMapper robotMapper;
    private final InspectionTaskMapper taskMapper;
    private final AlarmMapper alarmMapper;

    public DashboardOverviewVO overview() {
        List<Robot> robots = robotMapper.selectList(new LambdaQueryWrapper<Robot>()
                .eq(Robot::getEnabled, 1));
        long total = robots.size();
        long online = robots.stream().filter(r -> RobotStatus.ONLINE.name().equals(r.getStatus())).count();
        long charging = robots.stream().filter(r -> RobotStatus.CHARGING.name().equals(r.getStatus())).count();
        long offline = robots.stream().filter(r -> RobotStatus.OFFLINE.name().equals(r.getStatus())).count();
        long fault = robots.stream().filter(r -> RobotStatus.FAULT.name().equals(r.getStatus())).count();
        double onlineRate = total == 0 ? 0 : (double) online / total;

        LocalDate today = LocalDate.now();
        LocalDateTime dayStart = today.atStartOfDay();
        LocalDateTime dayEnd = today.plusDays(1).atStartOfDay();
        long todayTotal = count(taskMapper.selectCount(new LambdaQueryWrapper<InspectionTask>()
                .ge(InspectionTask::getCreatedAt, dayStart).lt(InspectionTask::getCreatedAt, dayEnd)));
        long running = count(taskMapper.selectCount(new LambdaQueryWrapper<InspectionTask>()
                .eq(InspectionTask::getStatus, TaskStatus.RUNNING.name())));
        long completedToday = count(taskMapper.selectCount(new LambdaQueryWrapper<InspectionTask>()
                .eq(InspectionTask::getStatus, TaskStatus.COMPLETED.name())
                .ge(InspectionTask::getFinishedAt, dayStart).lt(InspectionTask::getFinishedAt, dayEnd)));
        long failedToday = count(taskMapper.selectCount(new LambdaQueryWrapper<InspectionTask>()
                .eq(InspectionTask::getStatus, TaskStatus.FAILED.name())
                .ge(InspectionTask::getFinishedAt, dayStart).lt(InspectionTask::getFinishedAt, dayEnd)));
        long finished = completedToday + failedToday;
        double successRate = finished == 0 ? 0 : (double) completedToday / finished;

        List<String> openStatuses = List.of(AlarmStatus.OPEN.name(), AlarmStatus.ACKNOWLEDGED.name());
        long openTotal = count(alarmMapper.selectCount(new LambdaQueryWrapper<Alarm>()
                .in(Alarm::getStatus, openStatuses)));
        long openCritical = count(alarmMapper.selectCount(new LambdaQueryWrapper<Alarm>()
                .in(Alarm::getStatus, openStatuses).eq(Alarm::getAlarmLevel, AlarmLevel.CRITICAL.name())));
        long openWarning = count(alarmMapper.selectCount(new LambdaQueryWrapper<Alarm>()
                .in(Alarm::getStatus, openStatuses).eq(Alarm::getAlarmLevel, AlarmLevel.WARNING.name())));
        long alarmToday = count(alarmMapper.selectCount(new LambdaQueryWrapper<Alarm>()
                .ge(Alarm::getCreatedAt, dayStart).lt(Alarm::getCreatedAt, dayEnd)));

        return new DashboardOverviewVO(
                new DashboardOverviewVO.RobotStats(total, online, charging, offline, fault, onlineRate),
                new DashboardOverviewVO.TaskStats(todayTotal, running, completedToday, failedToday, successRate),
                new DashboardOverviewVO.AlarmStats(openTotal, openCritical, openWarning, alarmToday));
    }

    public List<AlarmTrendPoint> alarmTrend(int days) {
        validateDays(days);
        LocalDate today = LocalDate.now();
        LocalDate start = today.minusDays(days - 1L);
        List<Alarm> alarms = alarmMapper.selectList(new LambdaQueryWrapper<Alarm>()
                .ge(Alarm::getCreatedAt, start.atStartOfDay())
                .lt(Alarm::getCreatedAt, today.plusDays(1).atStartOfDay()));
        Map<LocalDate, long[]> counts = new HashMap<>();
        for (Alarm alarm : alarms) {
            if (alarm.getCreatedAt() == null) {
                continue;
            }
            long[] pair = counts.computeIfAbsent(alarm.getCreatedAt().toLocalDate(), key -> new long[2]);
            if (AlarmLevel.CRITICAL.name().equals(alarm.getAlarmLevel())) {
                pair[1]++;
            } else {
                pair[0]++;
            }
        }
        List<AlarmTrendPoint> result = new ArrayList<>();
        for (LocalDate date = start; !date.isAfter(today); date = date.plusDays(1)) {
            long[] pair = counts.getOrDefault(date, new long[2]);
            result.add(new AlarmTrendPoint(date.format(DATE_FORMAT), pair[0], pair[1], pair[0] + pair[1]));
        }
        return result;
    }

    public List<TaskTrendPoint> taskTrend(int days) {
        validateDays(days);
        LocalDate today = LocalDate.now();
        LocalDate start = today.minusDays(days - 1L);
        List<InspectionTask> tasks = taskMapper.selectList(new LambdaQueryWrapper<InspectionTask>()
                .ge(InspectionTask::getCreatedAt, start.atStartOfDay())
                .lt(InspectionTask::getCreatedAt, today.plusDays(1).atStartOfDay()));
        Map<LocalDate, long[]> counts = new HashMap<>();
        for (InspectionTask task : tasks) {
            if (task.getCreatedAt() == null) {
                continue;
            }
            long[] triple = counts.computeIfAbsent(task.getCreatedAt().toLocalDate(), key -> new long[3]);
            triple[0]++;
            if (TaskStatus.COMPLETED.name().equals(task.getStatus())) {
                triple[1]++;
            } else if (TaskStatus.FAILED.name().equals(task.getStatus())) {
                triple[2]++;
            }
        }
        List<TaskTrendPoint> result = new ArrayList<>();
        for (LocalDate date = start; !date.isAfter(today); date = date.plusDays(1)) {
            long[] triple = counts.getOrDefault(date, new long[3]);
            result.add(new TaskTrendPoint(date.format(DATE_FORMAT), triple[0], triple[1], triple[2]));
        }
        return result;
    }

    private void validateDays(int days) {
        if (days < 1 || days > 30) {
            throw BusinessException.badRequest("days 必须在 1-30 之间");
        }
    }

    private long count(Long value) {
        return value == null ? 0 : value;
    }
}
