package com.example.inspection.point;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.inspection.common.BusinessException;
import com.example.inspection.common.PageResult;
import com.example.inspection.common.enums.ValueType;
import com.example.inspection.point.dto.PointRequest;
import com.example.inspection.point.dto.PointVO;
import com.example.inspection.point.entity.InspectionPoint;
import com.example.inspection.point.mapper.InspectionPointMapper;
import com.example.inspection.result.mapper.InspectionImageMapper;
import com.example.inspection.route.mapper.RoutePointMapper;
import com.example.inspection.route.entity.RoutePoint;
import com.example.inspection.task.entity.TaskResult;
import com.example.inspection.task.mapper.TaskResultMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.util.List;

@Service
@RequiredArgsConstructor
public class PointService {

    private final InspectionPointMapper pointMapper;
    private final RoutePointMapper routePointMapper;
    private final TaskResultMapper taskResultMapper;

    public PageResult<PointVO> list(long page, long size, String keyword, String pointType, Boolean enabled) {
        LambdaQueryWrapper<InspectionPoint> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(keyword)) {
            wrapper.and(w -> w.like(InspectionPoint::getCode, keyword).or().like(InspectionPoint::getName, keyword));
        }
        if (StringUtils.hasText(pointType)) {
            wrapper.eq(InspectionPoint::getPointType, pointType);
        }
        if (enabled != null) {
            wrapper.eq(InspectionPoint::getEnabled, enabled ? 1 : 0);
        }
        wrapper.orderByDesc(InspectionPoint::getCreatedAt);
        Page<InspectionPoint> result = pointMapper.selectPage(
                new Page<>(Math.max(1, page), Math.min(100, Math.max(1, size))), wrapper);
        List<PointVO> list = result.getRecords().stream().map(this::toVO).toList();
        return PageResult.of(list, result.getTotal(), result.getCurrent(), result.getSize());
    }

    public List<String> types() {
        return pointMapper.selectDistinctPointTypes();
    }

    public PointVO get(Long id) {
        return toVO(requirePoint(id));
    }

    @Transactional
    public PointVO create(PointRequest request) {
        checkCodeUnique(request.code(), null);
        Validated validated = validate(request);
        InspectionPoint point = new InspectionPoint();
        point.setCode(request.code());
        apply(point, request, validated);
        pointMapper.insert(point);
        return toVO(pointMapper.selectById(point.getId()));
    }

    @Transactional
    public PointVO update(Long id, PointRequest request) {
        requirePoint(id);
        checkCodeUnique(request.code(), id);
        Validated validated = validate(request);
        InspectionPoint update = new InspectionPoint();
        update.setId(id);
        update.setCode(request.code());
        apply(update, request, validated);
        pointMapper.updateById(update);
        return get(id);
    }

    @Transactional
    public void delete(Long id) {
        requirePoint(id);
        Long routeRefs = routePointMapper.selectCount(new LambdaQueryWrapper<RoutePoint>()
                .eq(RoutePoint::getPointId, id));
        Long resultRefs = taskResultMapper.selectCount(new LambdaQueryWrapper<TaskResult>()
                .eq(TaskResult::getPointId, id));
        if ((routeRefs != null && routeRefs > 0) || (resultRefs != null && resultRefs > 0)) {
            throw BusinessException.conflict("点位已被路线或历史结果引用，无法删除，建议停用");
        }
        try {
            pointMapper.deleteById(id);
        } catch (DataIntegrityViolationException e) {
            throw BusinessException.conflict("点位已被引用，无法删除，建议停用");
        }
    }

    private void apply(InspectionPoint point, PointRequest request, Validated validated) {
        point.setName(request.name());
        point.setPointType(request.pointType());
        point.setValueType(validated.valueType().name());
        point.setUnit(StringUtils.hasText(request.unit()) ? request.unit() : null);
        point.setNormalMin(validated.normalMin());
        point.setNormalMax(validated.normalMax());
        point.setCriticalMin(validated.criticalMin());
        point.setCriticalMax(validated.criticalMax());
        point.setExpectedValue(validated.expectedValue());
        point.setCaptureImage(request.captureImage() ? 1 : 0);
        point.setPositionX(validated.positionX());
        point.setPositionY(validated.positionY());
        point.setEnabled(request.enabled() == null || request.enabled() ? 1 : 0);
        point.setRemark(request.remark());
    }

    private Validated validate(PointRequest request) {
        ValueType valueType;
        try {
            valueType = ValueType.valueOf(request.valueType());
        } catch (IllegalArgumentException e) {
            throw BusinessException.badRequest("读数类型不合法，仅支持 NUMBER / BOOLEAN");
        }
        BigDecimal positionX = request.positionX() == null ? BigDecimal.valueOf(50) : request.positionX();
        BigDecimal positionY = request.positionY() == null ? BigDecimal.valueOf(50) : request.positionY();
        checkPosition(positionX, "positionX");
        checkPosition(positionY, "positionY");
        checkScale(request.normalMin(), "normalMin");
        checkScale(request.normalMax(), "normalMax");
        checkScale(request.criticalMin(), "criticalMin");
        checkScale(request.criticalMax(), "criticalMax");

        if (valueType == ValueType.NUMBER) {
            if (request.expectedValue() != null) {
                throw BusinessException.badRequest("数值点位不能设置期望值");
            }
            checkRange(request);
            return new Validated(valueType, request.normalMin(), request.normalMax(),
                    request.criticalMin(), request.criticalMax(), null, positionX, positionY);
        }

        if (request.expectedValue() == null || (request.expectedValue() != 0 && request.expectedValue() != 1)) {
            throw BusinessException.badRequest("开关量点位期望值必须为 0 或 1");
        }
        if (request.normalMin() != null || request.normalMax() != null
                || request.criticalMin() != null || request.criticalMax() != null) {
            throw BusinessException.badRequest("开关量点位不能设置阈值");
        }
        return new Validated(valueType, null, null, null, null, request.expectedValue(), positionX, positionY);
    }

    private void checkRange(PointRequest request) {
        BigDecimal criticalMin = request.criticalMin();
        BigDecimal normalMin = request.normalMin();
        BigDecimal normalMax = request.normalMax();
        BigDecimal criticalMax = request.criticalMax();
        checkLowerUpper(criticalMin, normalMin, "临界下限不能大于正常下限");
        checkLowerUpper(normalMin, normalMax, "正常下限不能大于正常上限");
        checkLowerUpper(criticalMin, normalMax, "临界下限不能大于正常上限");
        checkLowerUpper(criticalMin, criticalMax, "临界下限不能大于临界上限");
        checkLowerUpper(normalMin, criticalMax, "正常下限不能大于临界上限");
        checkLowerUpper(normalMax, criticalMax, "正常上限不能大于临界上限");
    }

    private void checkLowerUpper(BigDecimal lower, BigDecimal upper, String message) {
        if (lower != null && upper != null && lower.compareTo(upper) > 0) {
            throw BusinessException.badRequest(message);
        }
    }

    private void checkPosition(BigDecimal value, String field) {
        if (value.compareTo(BigDecimal.ZERO) < 0 || value.compareTo(BigDecimal.valueOf(100)) > 0) {
            throw BusinessException.badRequest(field + " 必须在 0-100 之间");
        }
    }

    private void checkScale(BigDecimal value, String field) {
        if (value != null) {
            BigDecimal normalized = value.stripTrailingZeros();
            if (normalized.scale() > 3) {
                throw BusinessException.badRequest(field + " 最多保留 3 位小数");
            }
            if (normalized.abs().compareTo(new BigDecimal("999999999.999")) > 0) {
                throw BusinessException.badRequest(field + " 超出允许范围");
            }
        }
    }

    private InspectionPoint requirePoint(Long id) {
        InspectionPoint point = pointMapper.selectById(id);
        if (point == null) {
            throw BusinessException.notFound("点位不存在");
        }
        return point;
    }

    private void checkCodeUnique(String code, Long excludeId) {
        LambdaQueryWrapper<InspectionPoint> wrapper = new LambdaQueryWrapper<InspectionPoint>()
                .eq(InspectionPoint::getCode, code);
        if (excludeId != null) {
            wrapper.ne(InspectionPoint::getId, excludeId);
        }
        Long count = pointMapper.selectCount(wrapper);
        if (count != null && count > 0) {
            throw BusinessException.conflict("点位编号已存在");
        }
    }

    private PointVO toVO(InspectionPoint point) {
        PointVO vo = new PointVO();
        BeanUtils.copyProperties(point, vo);
        vo.setCaptureImage(point.getCaptureImage() != null && point.getCaptureImage() == 1);
        vo.setEnabled(point.getEnabled() != null && point.getEnabled() == 1);
        return vo;
    }

    private record Validated(ValueType valueType,
                             BigDecimal normalMin,
                             BigDecimal normalMax,
                             BigDecimal criticalMin,
                             BigDecimal criticalMax,
                             Integer expectedValue,
                             BigDecimal positionX,
                             BigDecimal positionY) {
    }
}
