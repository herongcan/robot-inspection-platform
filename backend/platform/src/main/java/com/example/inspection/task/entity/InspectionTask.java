package com.example.inspection.task.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("inspection_task")
public class InspectionTask {

    /** 主键 ID */
    @TableId(type = IdType.AUTO)
    private Long id;
    /** 任务编号，格式 T+yyyyMMddHHmmss+随机 */
    private String taskNo;
    /** 任务名称 */
    private String name;
    /** 执行机器人 ID */
    private Long robotId;
    /** 巡检路线 ID */
    private Long routeId;
    /** 由巡检计划生成时记录计划 ID */
    private Long planId;
    /** 计划触发幂等键 planId:fireAt */
    private String triggerKey;
    /** 调度类型：IMMEDIATE / SCHEDULED */
    private String scheduleType;
    /** 定时执行时刻（SCHEDULED 必填） */
    private LocalDateTime scheduledAt;
    /** 任务状态：PENDING / RUNNING / COMPLETED / FAILED / CANCELLED */
    private String status;
    /** 开始执行时间 */
    private LocalDateTime startedAt;
    /** 结束时间 */
    private LocalDateTime finishedAt;
    /** 总点位数 */
    private Integer totalPoints;
    /** 已完成点位数 */
    private Integer completedPoints;
    /** 告警数量 */
    private Integer alarmCount;
    /** 失败原因 */
    private String failReason;
    /** 创建人用户 ID */
    private Long createdBy;
    /** 备注 */
    private String remark;
    /** 创建时间 */
    private LocalDateTime createdAt;
    /** 更新时间 */
    private LocalDateTime updatedAt;
}
