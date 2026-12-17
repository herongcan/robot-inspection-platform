package com.example.inspection.alarm.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("alarm_handle")
public class AlarmHandle {

    /** 主键 ID */
    @TableId(type = IdType.AUTO)
    private Long id;
    /** 关联告警 ID */
    private Long alarmId;
    /** 处理动作：ACKNOWLEDGE / COMMENT / CLOSE */
    private String action;
    /** 操作人用户 ID */
    private Long operatorId;
    /** 操作人显示名快照 */
    private String operatorName;
    /** 处理备注 */
    private String comment;
    /** 创建时间 */
    private LocalDateTime createdAt;
    /** 更新时间 */
    private LocalDateTime updatedAt;
}
