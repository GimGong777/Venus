package io.venus.ui.dto;

/** UI 步骤的入参模型（创建/更新步骤、整体保存时使用），字段与 t_ui_case_step 一致（不含 id/caseId/sort/时间）。 */
public record UiStepDef(
        String name,
        String action,
        String locatorType,
        String locatorValue,
        /** 输入值 / 断言期望值 / URL / AI 指令（自然语言，可含 {参数}）。 */
        String inputValue,
        /** 步骤超时，空取用例默认。 */
        Integer timeoutMs,
        /** 成功后是否截图。 */
        Boolean screenshot,
        Boolean enable) {

    public boolean isEnabled() {
        return enable == null || enable;
    }

    public boolean isScreenshot() {
        return Boolean.TRUE.equals(screenshot);
    }
}
