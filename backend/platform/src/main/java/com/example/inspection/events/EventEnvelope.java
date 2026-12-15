package com.example.inspection.events;

import java.util.Map;

public record EventEnvelope(String type, Map<String, Object> data) {
}
