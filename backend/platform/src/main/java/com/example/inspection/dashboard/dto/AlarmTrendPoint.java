package com.example.inspection.dashboard.dto;

public record AlarmTrendPoint(String date, long warning, long critical, long total) {
}
