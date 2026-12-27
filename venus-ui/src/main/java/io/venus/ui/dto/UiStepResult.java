package io.venus.ui.dto;

/** 单个 UI 步骤的执行结果。selector = 定位器类型 + 空格 + 定位器值，无定位器为 null。 */
public record UiStepResult(
        int sort,
        String name,
        String action,
        String selector,
        String status,
        long durationMs,
        String pageUrl,
        /** 正式执行：相对 venus.ui.screenshot-dir 的路径。 */
        String screenshotPath,
        /** 调试模式：data URL；与 screenshotPath 二选一。 */
        String screenshotBase64,
        /** AI 步骤的回放决策等日志。 */
        String log,
        String errorMessage) {

    public static final String SUCCESS = "SUCCESS";
    public static final String FAILED = "FAILED";

    public boolean success() {
        return SUCCESS.equals(status);
    }
}
