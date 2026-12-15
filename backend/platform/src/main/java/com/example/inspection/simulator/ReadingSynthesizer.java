package com.example.inspection.simulator;

import com.example.inspection.common.enums.ValueType;
import com.example.inspection.point.entity.InspectionPoint;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Random;

/**
 * Generates simulated raw readings only. Alarm judgement always happens on
 * the platform side (AlarmEngine) using the task snapshot thresholds.
 */
@Component
public class ReadingSynthesizer {

    public BigDecimal generate(InspectionPoint point, Random random) {
        if (point == null) {
            return BigDecimal.valueOf(10 + random.nextDouble() * 80).setScale(2, RoundingMode.HALF_UP);
        }
        if (ValueType.BOOLEAN.name().equals(point.getValueType())) {
            int expected = point.getExpectedValue() == null ? 0 : point.getExpectedValue();
            int value = random.nextDouble() < 0.9 ? expected : 1 - expected;
            return BigDecimal.valueOf(value);
        }
        BigDecimal normalMin = point.getNormalMin();
        BigDecimal normalMax = point.getNormalMax();
        BigDecimal criticalMin = point.getCriticalMin();
        BigDecimal criticalMax = point.getCriticalMax();
        boolean hasNormal = normalMin != null || normalMax != null;
        double span = 10.0;
        if (normalMin != null && normalMax != null) {
            span = Math.max(1.0, Math.abs(normalMax.doubleValue() - normalMin.doubleValue()));
        } else if (normalMax != null) {
            span = Math.max(1.0, Math.abs(normalMax.doubleValue()) * 0.2);
        } else if (normalMin != null) {
            span = Math.max(1.0, Math.abs(normalMin.doubleValue()) * 0.2);
        }
        double roll = random.nextDouble();
        double value;
        if (!hasNormal) {
            value = 10 + random.nextDouble() * 80;
        } else if (roll < 0.85) {
            if (normalMin != null && normalMax != null) {
                double min = normalMin.doubleValue();
                double max = normalMax.doubleValue();
                value = min + random.nextDouble() * (max - min);
            } else if (normalMin != null) {
                value = normalMin.doubleValue() + random.nextDouble() * span * 0.5;
            } else {
                value = normalMax.doubleValue() - random.nextDouble() * span * 0.5;
            }
        } else if (roll < 0.95) {
            boolean above = normalMax != null && (normalMin == null || random.nextBoolean());
            double edge = above ? normalMax.doubleValue() : normalMin.doubleValue();
            BigDecimal criticalEdge = above ? criticalMax : criticalMin;
            if (criticalEdge != null && ((above && criticalEdge.doubleValue() > edge)
                    || (!above && criticalEdge.doubleValue() < edge))) {
                double c = criticalEdge.doubleValue();
                value = above ? edge + (c - edge) * (0.1 + random.nextDouble() * 0.7)
                        : edge - (edge - c) * (0.1 + random.nextDouble() * 0.7);
            } else {
                value = above ? edge + span * (0.05 + random.nextDouble() * 0.1)
                        : edge - span * (0.05 + random.nextDouble() * 0.1);
            }
        } else {
            boolean hasCritical = criticalMin != null || criticalMax != null;
            if (hasCritical) {
                boolean above = criticalMax != null && (criticalMin == null || random.nextBoolean());
                if (above) {
                    value = criticalMax.doubleValue() + span * (0.05 + random.nextDouble() * 0.15);
                } else {
                    value = criticalMin.doubleValue() - span * (0.05 + random.nextDouble() * 0.15);
                }
            } else {
                boolean above = normalMax != null;
                if (above) {
                    value = normalMax.doubleValue() + span * (0.05 + random.nextDouble() * 0.15);
                } else {
                    value = normalMin.doubleValue() - span * (0.05 + random.nextDouble() * 0.15);
                }
            }
        }
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP);
    }
}
