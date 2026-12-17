package com.example.inspection.common.enums;

import java.math.BigDecimal;

public enum RuleOperator {
    GT(">") {
        @Override
        public boolean matches(BigDecimal reading, BigDecimal threshold) {
            return reading.compareTo(threshold) > 0;
        }
    },
    GTE(">=") {
        @Override
        public boolean matches(BigDecimal reading, BigDecimal threshold) {
            return reading.compareTo(threshold) >= 0;
        }
    },
    LT("<") {
        @Override
        public boolean matches(BigDecimal reading, BigDecimal threshold) {
            return reading.compareTo(threshold) < 0;
        }
    },
    LTE("<=") {
        @Override
        public boolean matches(BigDecimal reading, BigDecimal threshold) {
            return reading.compareTo(threshold) <= 0;
        }
    },
    EQ("=") {
        @Override
        public boolean matches(BigDecimal reading, BigDecimal threshold) {
            return reading.compareTo(threshold) == 0;
        }
    },
    NE("!=") {
        @Override
        public boolean matches(BigDecimal reading, BigDecimal threshold) {
            return reading.compareTo(threshold) != 0;
        }
    };

    private final String symbol;

    RuleOperator(String symbol) {
        this.symbol = symbol;
    }

    public String symbol() {
        return symbol;
    }

    public abstract boolean matches(BigDecimal reading, BigDecimal threshold);
}
