package com.example.inspection.route;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.inspection.common.BusinessException;
import com.example.inspection.common.PageResult;
import com.example.inspection.point.entity.InspectionPoint;
import com.example.inspection.point.mapper.InspectionPointMapper;
import com.example.inspection.route.dto.RouteDetailVO;
import com.example.inspection.route.dto.RoutePointRequest;
import com.example.inspection.route.dto.RoutePointVO;
import com.example.inspection.route.dto.RouteRequest;
import com.example.inspection.route.dto.RouteVO;
import com.example.inspection.route.entity.InspectionRoute;
import com.example.inspection.route.entity.RoutePoint;
import com.example.inspection.route.mapper.InspectionRouteMapper;
import com.example.inspection.route.mapper.RoutePointMapper;
import com.example.inspection.task.entity.InspectionTask;
import com.example.inspection.task.mapper.InspectionTaskMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class RouteService {

    private final InspectionRouteMapper routeMapper;
    private final RoutePointMapper routePointMapper;
    private final InspectionPointMapper pointMapper;
    private final InspectionTaskMapper taskMapper;

    public PageResult<RouteVO> list(long page, long size, String keyword, Boolean enabled) {
        LambdaQueryWrapper<InspectionRoute> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(keyword)) {
            wrapper.like(InspectionRoute::getName, keyword);
        }
        if (enabled != null) {
            wrapper.eq(InspectionRoute::getEnabled, enabled ? 1 : 0);
        }
        wrapper.orderByDesc(InspectionRoute::getCreatedAt);
        Page<InspectionRoute> result = routeMapper.selectPage(
                new Page<>(Math.max(1, page), Math.min(100, Math.max(1, size))), wrapper);
        List<RouteVO> list = result.getRecords().stream().map(route -> {
            RouteVO vo = new RouteVO();
            fillVO(vo, route, pointCount(route.getId()));
            return vo;
        }).toList();
        return PageResult.of(list, result.getTotal(), result.getCurrent(), result.getSize());
    }

    public RouteDetailVO get(Long id) {
        InspectionRoute route = requireRoute(id);
        RouteDetailVO vo = new RouteDetailVO();
        List<RoutePoint> routePoints = routePointMapper.selectList(new LambdaQueryWrapper<RoutePoint>()
                .eq(RoutePoint::getRouteId, id).orderByAsc(RoutePoint::getSeq));
        fillVO(vo, route, routePoints.size());
        Map<Long, InspectionPoint> points = loadPoints(routePoints.stream().map(RoutePoint::getPointId).toList());
        vo.setPoints(routePoints.stream().map(rp -> {
            InspectionPoint point = points.get(rp.getPointId());
            return new RoutePointVO(rp.getPointId(),
                    point == null ? null : point.getCode(),
                    point == null ? null : point.getName(),
                    point == null ? null : point.getPointType(),
                    rp.getSeq(), rp.getDwellSeconds());
        }).toList());
        return vo;
    }

    @Transactional
    public RouteDetailVO create(RouteRequest request) {
        validatePoints(request.points(), Set.of());
        InspectionRoute route = new InspectionRoute();
        route.setName(request.name());
        route.setDescription(request.description());
        route.setEnabled(request.enabled() == null || request.enabled() ? 1 : 0);
        routeMapper.insert(route);
        replacePoints(route.getId(), request.points());
        return get(route.getId());
    }

    @Transactional
    public RouteDetailVO update(Long id, RouteRequest request) {
        requireRoute(id);
        Set<Long> existingPointIds = routePointMapper.selectList(new LambdaQueryWrapper<RoutePoint>()
                        .eq(RoutePoint::getRouteId, id)).stream()
                .map(RoutePoint::getPointId).collect(Collectors.toSet());
        validatePoints(request.points(), existingPointIds);

        InspectionRoute update = new InspectionRoute();
        update.setId(id);
        update.setName(request.name());
        update.setDescription(request.description());
        update.setEnabled(request.enabled() == null || request.enabled() ? 1 : 0);
        routeMapper.updateById(update);
        replacePoints(id, request.points());
        return get(id);
    }

    @Transactional
    public void delete(Long id) {
        requireRoute(id);
        Long taskCount = taskMapper.selectCount(new LambdaQueryWrapper<InspectionTask>()
                .eq(InspectionTask::getRouteId, id));
        if (taskCount != null && taskCount > 0) {
            throw BusinessException.conflict("路线存在关联任务，无法删除，可改为停用");
        }
        try {
            routeMapper.deleteById(id);
        } catch (DataIntegrityViolationException e) {
            throw BusinessException.conflict("路线存在关联记录，无法删除，可改为停用");
        }
    }

    private void validatePoints(List<RoutePointRequest> requests, Set<Long> existingPointIds) {
        if (requests == null || requests.isEmpty()) {
            throw BusinessException.badRequest("路线至少包含一个点位");
        }
        List<Long> pointIds = requests.stream().map(RoutePointRequest::pointId).distinct().toList();
        Map<Long, InspectionPoint> points = loadPoints(pointIds);
        for (RoutePointRequest request : requests) {
            InspectionPoint point = points.get(request.pointId());
            if (point == null) {
                throw BusinessException.badRequest("点位不存在: " + request.pointId());
            }
            boolean wasInRoute = existingPointIds.contains(request.pointId());
            if ((point.getEnabled() == null || point.getEnabled() != 1) && !wasInRoute) {
                throw BusinessException.badRequest("点位已停用，无法加入路线: " + point.getName());
            }
            int dwell = request.dwellSeconds() == null ? 3 : request.dwellSeconds();
            if (dwell < 1 || dwell > 60) {
                throw BusinessException.badRequest("点位停留秒数必须在 1-60 之间");
            }
        }
    }

    private void replacePoints(Long routeId, List<RoutePointRequest> requests) {
        routePointMapper.delete(new LambdaQueryWrapper<RoutePoint>().eq(RoutePoint::getRouteId, routeId));
        int seq = 1;
        for (RoutePointRequest request : requests) {
            RoutePoint routePoint = new RoutePoint();
            routePoint.setRouteId(routeId);
            routePoint.setPointId(request.pointId());
            routePoint.setSeq(seq++);
            routePoint.setDwellSeconds(request.dwellSeconds() == null ? 3 : request.dwellSeconds());
            routePointMapper.insert(routePoint);
        }
    }

    private Map<Long, InspectionPoint> loadPoints(List<Long> pointIds) {
        List<Long> distinctIds = pointIds.stream().distinct().toList();
        if (distinctIds.isEmpty()) {
            return Map.of();
        }
        return pointMapper.selectBatchIds(distinctIds).stream()
                .collect(Collectors.toMap(InspectionPoint::getId, Function.identity()));
    }

    private long pointCount(Long routeId) {
        Long count = routePointMapper.selectCount(new LambdaQueryWrapper<RoutePoint>()
                .eq(RoutePoint::getRouteId, routeId));
        return count == null ? 0 : count;
    }

    private InspectionRoute requireRoute(Long id) {
        InspectionRoute route = routeMapper.selectById(id);
        if (route == null) {
            throw BusinessException.notFound("路线不存在");
        }
        return route;
    }

    private void fillVO(RouteVO vo, InspectionRoute route, long pointCount) {
        BeanUtils.copyProperties(route, vo);
        vo.setEnabled(route.getEnabled() != null && route.getEnabled() == 1);
        vo.setPointCount((int) pointCount);
    }
}
