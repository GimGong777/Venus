package io.venus.execution.dto;

import io.venus.ui.dto.UiCaseResult;
import io.venus.ui.dto.UiStepResult;

import java.util.List;

/** UI 调试的响应体；顶层截图取第一个带截图的失败步骤，没有则取最后一个带截图的步骤。 */
public record UiDebugResultDTO(
        String status,
        String errorMessage,
        long durationMs,
        String pageUrl,
        String screenshotPath,
        String screenshotBase64,
        List<UiStepResult> steps) {

    public static UiDebugResultDTO of(UiCaseResult result) {
        List<UiStepResult> steps = result.steps() == null ? List.of() : result.steps();
        UiStepResult shot = null;
        for (UiStepResult step : steps) {
            boolean hasScreenshot = step.screenshotPath() != null || step.screenshotBase64() != null;
            if (hasScreenshot && (shot == null || shot.success())) {
                shot = step;
            }
        }
        return new UiDebugResultDTO(result.status(), result.message(), result.durationMs(), result.pageUrl(),
                shot == null ? null : shot.screenshotPath(), shot == null ? null : shot.screenshotBase64(), steps);
    }
}
