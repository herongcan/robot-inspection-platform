package com.example.inspection.gateway.dto;

import java.time.LocalDateTime;

public record HeartbeatResponse(LocalDateTime serverTime) {
}
