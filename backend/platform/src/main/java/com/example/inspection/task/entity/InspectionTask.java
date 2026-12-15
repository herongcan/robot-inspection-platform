package com.example.inspection.task.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("inspection_task")
public class InspectionTask {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String taskNo;
    private String name;
    private Long robotId;
    private Long routeId;
    private String scheduleType;
    private LocalDateTime scheduledAt;
    private String status;
    private LocalDateTime startedAt;
    private LocalDateTime finishedAt;
    private Integer totalPoints;
    private Integer completedPoints;
    private Integer alarmCount;
    private String failReason;
    private Long createdBy;
    private String remark;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
