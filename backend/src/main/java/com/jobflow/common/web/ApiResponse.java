package com.jobflow.common.web;

public record ApiResponse<T>(boolean success, T data, ApiError error, String requestId) {

    // record 组件 success 已自动生成访问器 success()，静态工厂不能与之同名同签名，故命名为 ok。
    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>(true, data, null, RequestIdContext.current());
    }

    public static ApiResponse<Void> ok() {
        return new ApiResponse<>(true, null, null, RequestIdContext.current());
    }

    public static ApiResponse<Void> error(ApiError error) {
        return new ApiResponse<>(false, null, error, RequestIdContext.current());
    }
}
