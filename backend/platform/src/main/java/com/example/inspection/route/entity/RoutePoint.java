package com.example.inspection.route.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("route_point")
public class RoutePoint {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long routeId;
    private Long pointId;
    private Integer seq;
    private Integer dwellSeconds;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
