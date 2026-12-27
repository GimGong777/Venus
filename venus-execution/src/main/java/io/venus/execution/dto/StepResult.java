package io.venus.execution.dto;

import java.util.List;
import java.util.Map;

/** 一次接口请求的执行结果；同时作为“接口调试”接口的响应体。 */
public record StepResult(
        String status,
        String errorMessage,
        RequestData request,
        ResponseData response,
        long durationMs,
        List<AssertionResult> assertions,
        List<ExtractorResult> extractors) {

    public static final String SUCCESS = "SUCCESS";
    public static final String FAILED = "FAILED";

    public boolean success() {
        return SUCCESS.equals(status);
    }

    /** 请求没有拿到响应（变量未定义、连接失败、超时等）时的失败结果。 */
    public static StepResult failed(RequestData request, String errorMessage, long durationMs) {
        return new StepResult(FAILED, errorMessage, request, null, durationMs, List.of(), List.of());
    }
}
