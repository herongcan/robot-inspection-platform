package com.example.inspection.alarm.engine;

import com.example.inspection.common.enums.AlarmLevel;

public record AlarmEvaluation(
        boolean abnormal,
        AlarmLevel level,
        String abnormalReason,
        String title,
        String description
) {

    public static AlarmEvaluation normal() {
        return new AlarmEvaluation(false, null, null, null, null);
    }

    public static AlarmEvaluation abnormal(AlarmLevel level, String reason, String title, String description) {
        return new AlarmEvaluation(true, level, reason, title, description);
    }
}
