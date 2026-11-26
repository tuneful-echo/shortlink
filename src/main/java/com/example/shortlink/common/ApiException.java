package com.example.shortlink.common;

/**
 * 业务异常。由 {@link GlobalExceptionHandler} 统一转成 HTTP 响应。
 */
public class ApiException extends RuntimeException {

    private final int code;
    private final int httpStatus;

    public ApiException(int code, int httpStatus, String message) {
        super(message);
        this.code = code;
        this.httpStatus = httpStatus;
    }

    public static ApiException badRequest(String message) {
        return new ApiException(40000, 400, message);
    }

    public static ApiException notFound(String message) {
        return new ApiException(40400, 404, message);
    }

    public static ApiException conflict(String message) {
        return new ApiException(40900, 409, message);
    }

    public static ApiException tooManyRequests(String message) {
        return new ApiException(42900, 429, message);
    }

    public int getCode() {
        return code;
    }

    public int getHttpStatus() {
        return httpStatus;
    }
}
