package com.example.inspection.alarm.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("alarm_handle")
public class AlarmHandle {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long alarmId;
    private String action;
    private Long operatorId;
    private String operatorName;
    private String comment;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
