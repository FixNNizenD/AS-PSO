package com.aspso.mvp.common.dto;

import java.time.Instant;

public record BaseResponse<T>(
        boolean success,
        T data,
        String error,
        Instant timestamp
) {
    public static <T> BaseResponse<T> ok(T data) {
        return new BaseResponse<>(true, data, null, Instant.now());
    }

    public static <T> BaseResponse<T> error(String message) {
        return new BaseResponse<>(false, null, message, Instant.now());
    }
}
