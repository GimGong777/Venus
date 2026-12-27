package io.venus.ui.service;

import io.venus.common.error.BizException;
import io.venus.ui.dto.UiStepDef;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class UiStepValidatorTest {

    private static final UiStepValidator.Context CTX = new UiStepValidator.Context(
            Map.of("user", "demo", "baseUrl", "http://127.0.0.1:18080"), false, 10_000, 60_000);

    private static UiStepDef step(String action, String locatorType, String locatorValue, String input, Integer timeout) {
        return new UiStepDef("步骤", action, locatorType, locatorValue, input, timeout, null, null);
    }

    @Test
    void navigatesWithRelativePathOrAbsoluteUrl() {
        assertThat(UiStepValidator.validate(step("NAVIGATE", null, null, "/login", null), 1, CTX)
                .inputValue()).isEqualTo("/login");
        assertThat(UiStepValidator.validate(step("NAVIGATE", null, null, "{{baseUrl}}/login", null), 1, CTX)
                .action().name()).isEqualTo("NAVIGATE");
    }

    @Test
    void navigateRejectsDangerousSchemes() {
        for (String url : new String[]{"javascript:alert(1)", "file:///etc/passwd", "data:text/html,x", "ftp://h/a"}) {
            assertThatThrownBy(() -> UiStepValidator.validate(step("NAVIGATE", null, null, url, null), 1, CTX))
                    .as(url).isInstanceOf(BizException.class)
                    .hasMessageContaining("NAVIGATE 地址");
        }
    }

    @Test
    void navigateRejectsBlankAndBareText() {
        assertThatThrownBy(() -> UiStepValidator.validate(step("NAVIGATE", null, null, " ", null), 1, CTX))
                .isInstanceOf(BizException.class);
        assertThatThrownBy(() -> UiStepValidator.validate(step("NAVIGATE", null, null, "login", null), 1, CTX))
                .isInstanceOf(BizException.class);
    }

    @Test
    void locatorRequiredForElementActions() {
        assertThatThrownBy(() -> UiStepValidator.validate(step("CLICK", null, null, null, null), 1, CTX))
                .isInstanceOf(BizException.class).hasMessageContaining("定位器类型");
        assertThatThrownBy(() -> UiStepValidator.validate(step("CLICK", "CSS", "  ", null, null), 1, CTX))
                .isInstanceOf(BizException.class).hasMessageContaining("缺少定位器值");
        assertThatThrownBy(() -> UiStepValidator.validate(step("CLICK", "ID", "#a", null, null), 1, CTX))
                .isInstanceOf(BizException.class).hasMessageContaining("定位器类型");
    }

    @Test
    void inputRequiredForFillAndAssertions() {
        assertThatThrownBy(() -> UiStepValidator.validate(step("FILL", "CSS", "#a", "", null), 1, CTX))
                .isInstanceOf(BizException.class).hasMessageContaining("缺少输入值");
        assertThatThrownBy(() -> UiStepValidator.validate(step("ASSERT_TEXT", "CSS", "#a", null, null), 1, CTX))
                .isInstanceOf(BizException.class);
        // CLICK / ASSERT_VISIBLE 不需要输入值
        assertThat(UiStepValidator.validate(step("ASSERT_VISIBLE", "CSS", "#a", null, null), 1, CTX).inputValue())
                .isNull();
    }

    @Test
    void actionsWithoutLocatorAreAccepted() {
        assertThat(UiStepValidator.validate(step("SCREENSHOT", null, null, null, null), 1, CTX).action().name())
                .isEqualTo("SCREENSHOT");
        assertThat(UiStepValidator.validate(step("ASSERT_URL", null, null, "/home", null), 1, CTX).inputValue())
                .isEqualTo("/home");
    }

    @Test
    void timeoutMustBeWithinRange() {
        assertThatThrownBy(() -> UiStepValidator.validate(step("CLICK", "CSS", "#a", null, 999), 1, CTX))
                .isInstanceOf(BizException.class).hasMessageContaining("超时");
        assertThatThrownBy(() -> UiStepValidator.validate(step("CLICK", "CSS", "#a", null, 60_001), 1, CTX))
                .isInstanceOf(BizException.class).hasMessageContaining("超时");
        assertThat(UiStepValidator.validate(step("CLICK", "CSS", "#a", null, 1000), 1, CTX).timeoutMs())
                .isEqualTo(1000);
    }

    @Test
    void agentStepsRequireAgentEnabled() {
        UiStepDef agent = step("AGENT_ACT", null, null, "点新增", 30_000);
        assertThatThrownBy(() -> UiStepValidator.validate(agent, 1, CTX))
                .isInstanceOf(BizException.class).hasMessageContaining("AI 步骤未启用");

        UiStepValidator.Context enabled = new UiStepValidator.Context(CTX.variables(), true, 10_000, 60_000);
        assertThat(UiStepValidator.validate(agent, 1, enabled).action().name()).isEqualTo("AGENT_ACT");
    }

    @Test
    void agentParamsMustBeDefined() {
        UiStepValidator.Context enabled = new UiStepValidator.Context(Map.of("user", "demo"), true, 10_000, 60_000);

        assertThat(UiStepValidator.validate(step("AGENT_ACT", null, null, "填 {user} 后保存", 30_000), 1, enabled)
                .inputValue()).isEqualTo("填 {user} 后保存");
        assertThatThrownBy(() -> UiStepValidator.validate(step("AGENT_ACT", null, null, "填 {nope} 后保存", 30_000), 1, enabled))
                .isInstanceOf(BizException.class).hasMessageContaining("未定义的变量: {nope}");
        // 内置变量可用
        assertThat(UiStepValidator.validate(step("AGENT_ACT", null, null, "填 {$uuid}", 30_000), 1, enabled)
                .inputValue()).isEqualTo("填 {$uuid}");
        // 变量未知时（调试草稿）跳过该检查
        UiStepValidator.Context unknown = new UiStepValidator.Context(null, true, 10_000, 60_000);
        assertThat(UiStepValidator.validate(step("AGENT_ACT", null, null, "填 {anything}", 30_000), 1, unknown)
                .inputValue()).isEqualTo("填 {anything}");
    }

    @Test
    void nameIsRequiredAndLengthLimited() {
        assertThatThrownBy(() -> UiStepValidator.validate(new UiStepDef(" ", "CLICK", "CSS", "#a", null, null, null, null),
                1, CTX)).isInstanceOf(BizException.class).hasMessageContaining("名称不能为空");
        String longName = "长".repeat(101);
        assertThatThrownBy(() -> UiStepValidator.validate(new UiStepDef(longName, "CLICK", "CSS", "#a", null, null, null, null),
                1, CTX)).isInstanceOf(BizException.class).hasMessageContaining("100");
    }

    @Test
    void enabledDefaultsToTrueAndExplicitFalseIsKept() {
        assertThat(UiStepValidator.validate(new UiStepDef("n", "CLICK", "CSS", "#a", null, null, null, null), 1, CTX)
                .enable()).isTrue();
        assertThat(UiStepValidator.validate(new UiStepDef("n", "CLICK", "CSS", "#a", null, null, null, false), 1, CTX)
                .enable()).isFalse();
    }

    @Test
    void variablesAreValidated() {
        assertThatThrownBy(() -> UiStepValidator.validateVariables(Map.of("1bad", "v"), 1000))
                .isInstanceOf(BizException.class).hasMessageContaining("变量名不合法");
        assertThatThrownBy(() -> UiStepValidator.validateVariables(Map.of("$uuid", "v"), 1000))
                .isInstanceOf(BizException.class).hasMessageContaining("内置变量冲突");
        assertThatThrownBy(() -> UiStepValidator.validateVariables(Map.of("big", "x".repeat(2001)), 100_000))
                .isInstanceOf(BizException.class).hasMessageContaining("2000");
        assertThatThrownBy(() -> UiStepValidator.validateVariables(Map.of("a", "x".repeat(600)), 100))
                .isInstanceOf(BizException.class).hasMessageContaining("超过上限");
        UiStepValidator.validateVariables(Map.of("ok", "v"), 1000);
    }
}
