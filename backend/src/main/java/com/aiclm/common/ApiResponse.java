package com.aiclm.common;

/**
 * 统一返回结构：code、message、data（code 为业务状态码，与 HTTP 状态码分离）
 */
public record ApiResponse<T>(int code, String message, T data) {

    public static final int CODE_SUCCESS = 0;
    public static final int CODE_BAD_REQUEST = 40001;
    public static final int CODE_UNAUTHORIZED = 40101;
    public static final int CODE_FORBIDDEN = 40301;
    public static final int CODE_NOT_FOUND = 40401;
    public static final int CODE_CONFLICT = 40901;
    public static final int CODE_ERROR = 50000;

    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>(CODE_SUCCESS, "success", data);
    }

    public static ApiResponse<Void> ok() {
        return new ApiResponse<>(CODE_SUCCESS, "success", null);
    }

    public static <T> ApiResponse<T> fail(int code, String message, T data) {
        return new ApiResponse<>(code, message, data);
    }
}
