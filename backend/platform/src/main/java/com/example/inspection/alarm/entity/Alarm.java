package com.example.inspection.alarm.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("alarm")
public class Alarm {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String alarmNo;
    private String alarmLevel;
    private String title;
    private String description;
    private Long robotId;
    private Long taskId;
    private Long pointId;
    private Long resultId;
    private String status;
    private Long acknowledgedBy;
    private LocalDateTime acknowledgedAt;
    private Long closedBy;
    private LocalDateTime closedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
