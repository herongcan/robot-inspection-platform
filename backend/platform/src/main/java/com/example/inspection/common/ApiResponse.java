package com.example.inspection.common;

public record ApiResponse<T>(int code, String message, T data) {

    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>(ErrorCodes.SUCCESS, "ok", data);
    }

    public static <T> ApiResponse<T> ok() {
        return new ApiResponse<>(ErrorCodes.SUCCESS, "ok", null);
    }

    public static <T> ApiResponse<T> error(int code, String message) {
        return new ApiResponse<>(code, message, null);
    }
}
