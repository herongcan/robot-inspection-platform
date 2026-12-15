package com.example.inspection.auth.dto;

public record LoginResponse(String token, UserInfo user) {
}
