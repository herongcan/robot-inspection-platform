package com.example.inspection.alarm.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("alarm")
public class Alarm {

    /** 主键 ID */
    @TableId(type = IdType.AUTO)
    private Long id;
    /** 告警编号，格式 A+yyyyMMddHHmmss+随机 */
    private String alarmNo;
    /** 告警级别：WARNING / CRITICAL */
    private String alarmLevel;
    /** 告警标题 */
    private String title;
    /** 告警描述 */
    private String description;
    /** 关联机器人 ID */
    private Long robotId;
    /** 关联巡检任务 ID */
    private Long taskId;
    /** 关联巡检点位 ID */
    private Long pointId;
    /** 关联任务结果行 ID，一条结果最多对应一条告警 */
    private Long resultId;
    /** 命中的自定义规则 ID；内置阈值规则为空 */
    private Long ruleId;
    /** 规则标识：THRESHOLD 或 RULE:{id} */
    private String ruleKey;
    /** 活动告警去重键 robotId:pointId:ruleKey，关闭或恢复后置空 */
    private String activeKey;
    /** 活动期间命中次数 */
    private Integer occurrenceCount;
    /** 首次异常时间 */
    private LocalDateTime firstOccurredAt;
    /** 最近异常时间 */
    private LocalDateTime lastOccurredAt;
    /** 读数恢复正常导致自动恢复的时间 */
    private LocalDateTime recoveredAt;
    /** 告警状态：OPEN / ACKNOWLEDGED / CLOSED / RECOVERED */
    private String status;
    /** 确认人用户 ID */
    private Long acknowledgedBy;
    /** 确认时间 */
    private LocalDateTime acknowledgedAt;
    /** 关闭人用户 ID */
    private Long closedBy;
    /** 关闭时间 */
    private LocalDateTime closedAt;
    /** 创建时间 */
    private LocalDateTime createdAt;
    /** 更新时间 */
    private LocalDateTime updatedAt;
}
