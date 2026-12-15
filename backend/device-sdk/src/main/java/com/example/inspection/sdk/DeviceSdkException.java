package com.example.inspection.sdk;

public class DeviceSdkException extends RuntimeException {

    private final int httpStatus;
    private final int code;

    public DeviceSdkException(String message, int httpStatus, int code) {
        super(message);
        this.httpStatus = httpStatus;
        this.code = code;
    }

    public DeviceSdkException(String message, int httpStatus, int code, Throwable cause) {
        super(message, cause);
        this.httpStatus = httpStatus;
        this.code = code;
    }

    public int getHttpStatus() {
        return httpStatus;
    }

    public int getCode() {
        return code;
    }
}
