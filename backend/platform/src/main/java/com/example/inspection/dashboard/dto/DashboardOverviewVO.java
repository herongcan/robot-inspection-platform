package com.example.inspection.dashboard.dto;

public record DashboardOverviewVO(RobotStats robot, TaskStats task, AlarmStats alarm) {

    public record RobotStats(long total, long online, long charging, long offline, long fault, double onlineRate) {
    }

    public record TaskStats(long todayTotal, long running, long completedToday, long failedToday, double successRate) {
    }

    public record AlarmStats(long openTotal, long openCritical, long openWarning, long todayTotal) {
    }
}
