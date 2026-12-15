package com.example.inspection.route.dto;

public record RoutePointVO(
        Long pointId,
        String pointCode,
        String pointName,
        String pointType,
        Integer seq,
        Integer dwellSeconds
) {
}
