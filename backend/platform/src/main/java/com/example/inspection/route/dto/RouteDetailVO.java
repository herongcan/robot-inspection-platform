package com.example.inspection.route.dto;

import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.List;

@Data
@EqualsAndHashCode(callSuper = true)
public class RouteDetailVO extends RouteVO {

    private List<RoutePointVO> points;
}
