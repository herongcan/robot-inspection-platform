package com.example.inspection.common;

import lombok.Getter;

@Getter
public class BusinessException extends RuntimeException {

    private final int httpStatus;
    private final int code;

    public BusinessException(int httpStatus, int code, String message) {
        super(message);
        this.httpStatus = httpStatus;
        this.code = code;
    }

    public static BusinessException badRequest(String message) {
        return new BusinessException(400, ErrorCodes.BAD_REQUEST, message);
    }

    public static BusinessException unauthorized(String message) {
        return new BusinessException(401, ErrorCodes.UNAUTHORIZED, message);
    }

    public static BusinessException forbidden(String message) {
        return new BusinessException(403, ErrorCodes.FORBIDDEN, message);
    }

    public static BusinessException notFound(String message) {
        return new BusinessException(404, ErrorCodes.NOT_FOUND, message);
    }

    public static BusinessException conflict(String message) {
        return new BusinessException(409, ErrorCodes.CONFLICT, message);
    }

    public static BusinessException unavailable(String message) {
        return new BusinessException(503, ErrorCodes.SERVICE_UNAVAILABLE, message);
    }
}
