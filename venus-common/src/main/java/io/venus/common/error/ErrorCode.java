package io.venus.common.error;

/** 业务错误码：4 位业务码 + 对应的 HTTP 状态。 */
public enum ErrorCode {
    OK(0, 200, "OK"),
    INVALID_PARAM(1001, 400, "参数校验失败"),
    UNAUTHORIZED(1002, 401, "未登录或登录已失效"),
    FORBIDDEN(1003, 403, "无权限"),
    NOT_FOUND(1004, 404, "资源不存在"),
    CONFLICT(1005, 409, "状态冲突"),
    LOGIN_FAILED(2001, 400, "用户名或密码错误"),
    USER_DISABLED(2002, 403, "账号已禁用"),
    API_NOT_FOUND(4001, 404, "接口不存在"),
    UI_CASE_NOT_FOUND(4002, 404, "UI 用例不存在"),
    TASK_NOT_FOUND(5001, 404, "任务不存在"),
    TASK_STATE_INVALID(5002, 409, "任务状态不允许该操作"),
    EXECUTOR_ERROR(6001, 502, "执行器错误"),
    EXECUTION_TIMEOUT(6002, 504, "执行超时"),
    UI_EXECUTOR_ERROR(7001, 502, "UI 执行错误"),
    UI_RUNTIME_UNAVAILABLE(7002, 503, "UI 运行时不可用"),
    SCREENSHOT_FAILED(7003, 500, "截图保存失败"),
    UI_TARGET_NOT_ALLOWED(7004, 400, "被测地址不被允许"),
    UI_EXECUTOR_BUSY(7005, 409, "UI 执行器忙"),
    UNKNOWN(9001, 500, "未知异常");

    private final int code;
    private final int httpStatus;
    private final String message;

    ErrorCode(int code, int httpStatus, String message) {
        this.code = code;
        this.httpStatus = httpStatus;
        this.message = message;
    }

    public int code() {
        return code;
    }

    public int httpStatus() {
        return httpStatus;
    }

    public String message() {
        return message;
    }
}
