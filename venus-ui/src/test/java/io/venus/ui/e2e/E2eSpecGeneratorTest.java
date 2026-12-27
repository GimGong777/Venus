package io.venus.ui.e2e;

import io.venus.ui.entity.po.UiCasePO;
import io.venus.ui.entity.po.UiCaseStepPO;
import io.venus.ui.config.UiProperties;
import io.venus.ui.enums.UiAction;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class E2eSpecGeneratorTest {

    private final UiProperties props = new UiProperties();
    private final E2eSpecGenerator generator = new E2eSpecGenerator(props);

    private static UiCaseStepPO step(int sort, UiAction action, String name, String locatorType, String locatorValue,
                                   String input, Integer timeout, Boolean screenshot, Boolean enable) {
        UiCaseStepPO s = new UiCaseStepPO();
        s.setSort(sort);
        s.setName(name);
        s.setAction(action.name());
        s.setLocatorType(locatorType);
        s.setLocatorValue(locatorValue);
        s.setInputValue(input);
        s.setTimeoutMs(timeout);
        s.setScreenshot(screenshot);
        s.setEnable(enable);
        return s;
    }

    private static UiCasePO caseWith(String name, String strategy, String agentContext) {
        UiCasePO c = new UiCasePO();
        c.setName(name);
        c.setFailureStrategy(strategy);
        c.setAgentContext(agentContext);
        c.setCaseTimeoutMs(60_000);
        return c;
    }

    @Test
    void mapsEveryDeterministicAction() {
        List<UiCaseStepPO> steps = List.of(
                step(1, UiAction.NAVIGATE, "导航", null, null, "/login", 5000, null, null),
                step(2, UiAction.CLICK, "点击", "CSS", "#submit", null, 5000, null, null),
                step(3, UiAction.FILL, "输入", "CSS", "#user", "demo", 5000, null, null),
                step(4, UiAction.SELECT, "选择", "CSS", "#city", "北京", 5000, null, null),
                step(5, UiAction.PRESS, "按键", "CSS", "#user", "Enter", 5000, null, null),
                step(6, UiAction.WAIT, "等待", null, null, null, 1000, null, null),
                step(7, UiAction.WAIT_FOR, "等元素", "TEXT", "欢迎", null, 5000, null, null),
                step(8, UiAction.ASSERT_TEXT, "断言文本", "TEST_ID", "msg", "成功", 5000, null, null),
                step(9, UiAction.ASSERT_VISIBLE, "断言可见", "XPATH", "//div", null, 5000, null, null),
                step(10, UiAction.ASSERT_URL, "断言地址", null, null, "/home", 5000, null, null),
                step(11, UiAction.ASSERT_TITLE, "断言标题", null, null, "首页", 5000, null, null),
                step(12, UiAction.SCREENSHOT, "截图", null, null, null, null, null, null));

        String spec = generator.generate(caseWith("全动作", "STOP", null), steps);

        assertThat(spec).contains("await app.open(tpl(\"/login\"));");
        assertThat(spec).contains("browser.locator(tpl(\"#submit\")).click({ timeout: 5000 });");
        assertThat(spec).contains(".fill(tpl(\"demo\"), { timeout: 5000 });");
        assertThat(spec).contains(".selectOption({ label: tpl(\"北京\") }, { timeout: 5000 });");
        assertThat(spec).contains(".press(tpl(\"Enter\"), { timeout: 5000 });");
        assertThat(spec).contains("setTimeout(resolve, 1000)");
        assertThat(spec).contains("screen.getByText(tpl(\"欢迎\"), { exact: false }).waitFor({ state: 'visible'");
        assertThat(spec).contains("screen.getByTestId(tpl(\"msg\"))");
        assertThat(spec).contains("expect(browser.locator(\"xpath=\" + \"//div\")).toBeVisible");
        assertThat(spec).contains("toHaveURL(re(expectValue(tpl(\"/home\")))");
        assertThat(spec).contains("toHaveTitle(re(expectValue(tpl(\"首页\")))");
        assertThat(spec).contains("return app.screenshot(`step-12`);");
    }

    @Test
    void keepsVariableReferencesAndEscapesUserInput() {
        String nasty = "a\"b'c`d${x}\\e\nf\tg";
        String spec = generator.generate(caseWith("转义", "STOP", null),
                List.of(step(1, UiAction.FILL, "输入", "CSS", "#a\"" + nasty, nasty, null, null, null)));

        assertThat(spec).contains("tpl(\"{{user}}\")".replace("{{user}}", nasty.replace("\\", "\\\\")
                .replace("\"", "\\\"").replace("\n", "\\n").replace("\t", "\\t")));
        // 变量引用原样保留在字面量里
        String withVar = generator.generate(caseWith("变量", "STOP", null),
                List.of(step(1, UiAction.FILL, "输入", "CSS", "#a", "{{user}}", null, null, null)));
        assertThat(withVar).contains("tpl(\"{{user}}\")");
    }

    @Test
    void jsonLiteralEscapesBackticksAndTemplateSyntax() {
        assertThat(E2eSpecGenerator.literal("a`b${c}d")).isEqualTo("\"a`b${c}d\"");
        assertThat(E2eSpecGenerator.literal("line1\nline2")).isEqualTo("\"line1\\nline2\"");
        assertThat(E2eSpecGenerator.literal(null)).isEqualTo("null");
        assertThat(E2eSpecGenerator.literal("中文")).isEqualTo("\"中文\"");
    }

    @Test
    void onlyEnabledStepsAreGeneratedAndSorted() {
        List<UiCaseStepPO> steps = new ArrayList<>(List.of(
                step(2, UiAction.CLICK, "第二", "CSS", "#b", null, null, null, null),
                step(1, UiAction.CLICK, "第一", "CSS", "#a", null, null, null, null),
                step(3, UiAction.CLICK, "停用", "CSS", "#c", null, null, null, false)));

        String spec = generator.generate(caseWith("过滤", "STOP", null), steps);

        assertThat(spec.indexOf("第一")).isLessThan(spec.indexOf("第二"));
        assertThat(spec).doesNotContain("停用");
    }

    @Test
    void emptyStepsAreRejected() {
        assertThatThrownBy(() -> generator.generate(caseWith("空", "STOP", null), List.of()))
                .isInstanceOf(io.venus.common.error.BizException.class)
                .hasMessageContaining("没有启用的步骤");
    }

    @Test
    void agentStepsGenerateParamsAndUniqueForBuiltins() {
        UiProperties agentProps = new UiProperties();
        agentProps.getAgent().setEnabled(true);
        E2eSpecGenerator agentGenerator = new E2eSpecGenerator(agentProps);

        String spec = agentGenerator.generate(caseWith("AI", "CONTINUE", "订单页说明"),
                List.of(step(1, UiAction.AGENT_ACT, "AI 操作", null, null, "填 {user} 并保存", 30_000, null, null)));

        assertThat(spec).contains("import { expect } from 'e2e';");
        assertThat(spec).contains("await agent.act(\"填 {user} 并保存\", { params: { \"user\": tpl(\"{{user}}\") }, timeout: 30000 });");
        assertThat(spec).contains("agentContext: \"订单页说明\"");
        assertThat(spec).contains("failureStrategy: \"CONTINUE\"");
    }

    @Test
    void builtinAgentParamsAreWrappedInUnique() {
        UiProperties agentProps = new UiProperties();
        agentProps.getAgent().setEnabled(true);
        E2eSpecGenerator agentGenerator = new E2eSpecGenerator(agentProps);

        String spec = agentGenerator.generate(caseWith("AI", "STOP", null),
                List.of(step(1, UiAction.AGENT_ASSERT, "AI 断言", null, null, "订单号 {$uuid}", 30_000, null, null)));

        assertThat(spec).contains("unique(tpl(\"{{$uuid}}\"))");
        assertThat(spec).contains("await agent.assert(");
    }

    @Test
    void agentContextIsIgnoredWithoutAgentSteps() {
        String spec = generator.generate(caseWith("无 AI", "STOP", "不该出现"), List.of(
                step(1, UiAction.CLICK, "点击", "CSS", "#a", null, null, null, null)));

        assertThat(spec).doesNotContain("agentContext");
        assertThat(spec).doesNotContain("agent");
    }

    @Test
    void screenshotFlagAddsScreenshotAfterSuccessfulStep() {
        String spec = generator.generate(caseWith("截图", "STOP", null), List.of(
                step(1, UiAction.CLICK, "点击", "CSS", "#a", null, null, true, null)));

        assertThat(spec).contains("return app.screenshot(`step-1`);");
    }

    @Test
    void screenIsOnlyDestructuredWhenNeeded() {
        String withoutScreen = generator.generate(caseWith("无", "STOP", null),
                List.of(step(1, UiAction.CLICK, "点击", "CSS", "#a", null, null, null, null)));
        String withScreen = generator.generate(caseWith("有", "STOP", null),
                List.of(step(1, UiAction.CLICK, "点击", "TEXT", "欢迎", null, null, null, null)));

        assertThat(withoutScreen).contains("async ({ app, browser }) =>");
        assertThat(withScreen).contains("async ({ app, browser, screen }) =>");
    }
}
