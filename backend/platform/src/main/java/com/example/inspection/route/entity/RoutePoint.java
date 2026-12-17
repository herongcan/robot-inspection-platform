package com.example.inspection.route.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("route_point")
public class RoutePoint {

    /** 主键 ID */
    @TableId(type = IdType.AUTO)
    private Long id;
    /** 路线 ID */
    private Long routeId;
    /** 点位 ID */
    private Long pointId;
    /** 点位顺序（从 1 开始） */
    private Integer seq;
    /** 点位停留秒数（1-60） */
    private Integer dwellSeconds;
    /** 创建时间 */
    private LocalDateTime createdAt;
    /** 更新时间 */
    private LocalDateTime updatedAt;
}
