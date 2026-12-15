package com.example.inspection.route.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class RouteVO {

    private Long id;
    private String name;
    private String description;
    private Boolean enabled;
    private Integer pointCount;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
