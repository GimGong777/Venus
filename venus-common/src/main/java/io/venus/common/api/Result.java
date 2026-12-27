package io.venus.common.api;

import io.venus.common.error.ErrorCode;

/** 统一响应体。 */
public record Result<T>(int code, String message, T data) {

    public static <T> Result<T> ok(T data) {
        return new Result<>(0, "OK", data);
    }

    public static Result<Void> ok() {
        return new Result<>(0, "OK", null);
    }

    public static <T> Result<T> fail(ErrorCode ec, String msg) {
        return new Result<>(ec.code(), (msg == null || msg.isBlank()) ? ec.message() : msg, null);
    }
}
