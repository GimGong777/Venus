package io.venus.ui.dto;

import java.util.List;

/** UI 用例的执行结果；只有执行到的步骤才会出现在 steps 里。 */
public record UiCaseResult(
        String status,
        String message,
        long durationMs,
        String pageUrl,
        List<UiStepResult> steps) {

    public static final String SUCCESS = "SUCCESS";
    public static final String FAILED = "FAILED";

    public boolean success() {
        return SUCCESS.equals(status);
    }

    public long failedCount() {
        return steps == null ? 0 : steps.stream().filter(s -> !s.success()).count();
    }
}
