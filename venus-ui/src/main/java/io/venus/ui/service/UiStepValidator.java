package io.venus.ui.service;

import io.venus.common.error.BizException;
import io.venus.common.error.ErrorCode;
import io.venus.ui.config.UiProperties;
import io.venus.ui.e2e.E2eSpecGenerator;
import io.venus.ui.e2e.UiTargetValidator;
import io.venus.ui.enums.UiAction;
import io.venus.ui.enums.UiLocator;
import io.venus.ui.dto.UiStepDef;

import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * UI 步骤校验（详细设计 6.3.3 / 6.3.4）：动作必填项、定位器、超时范围、NAVIGATE 协议、AI 指令参数。
 * 校验通过后返回归一化字段；任何不合法都抛 INVALID_PARAM，不生成半截步骤。
 */
public final class UiStepValidator {

    /** 变量名规则，与场景/用例变量一致。 */
    public static final Pattern VAR_NAME = Pattern.compile("^[A-Za-z_][A-Za-z0-9_.-]*$");
    private static final Set<String> BUILTIN_VARIABLES = Set.of("$timestamp", "$uuid", "$randomInt");
    private static final int MAX_NAME_LENGTH = 100;
    private static final int MAX_LOCATOR_LENGTH = 500;
    private static final int MAX_INPUT_LENGTH = 2000;

    private UiStepValidator() {
    }

    /**
     * 校验上下文。
     *
     * @param variables    已知变量（用例变量 + 环境变量 + 内置变量）；null 表示未知，跳过“AI 参数必须已定义”的检查
     * @param agentEnabled venus.ui.agent.enabled
     */
    public record Context(Map<String, String> variables, boolean agentEnabled, int defaultTimeoutMs, int maxTimeoutMs) {

        public boolean variableKnown(String name) {
            return BUILTIN_VARIABLES.contains(name) || (variables != null && variables.containsKey(name));
        }

        public boolean variablesKnown() {
            return variables != null;
        }
    }

    /** 归一化后的步骤字段。 */
    public record Normalized(UiAction action, String name, String locatorType, String locatorValue, String inputValue,
                            Integer timeoutMs, boolean screenshot, boolean enable) {
    }

    public static Normalized validate(UiStepDef def, int sort, Context ctx) {
        if (def == null) {
            throw new BizException(ErrorCode.INVALID_PARAM, "步骤不能为空: #" + sort);
        }
        UiAction action = UiAction.parse(def.action())
                .orElseThrow(() -> new BizException(ErrorCode.INVALID_PARAM, "不支持的步骤动作: " + def.action()));
        if (action.isAgent() && !ctx.agentEnabled()) {
            throw new BizException(ErrorCode.INVALID_PARAM, "AI 步骤未启用（venus.ui.agent.enabled=false）: " + action);
        }
        String name = trim(def.name());
        if (name.isEmpty()) {
            throw new BizException(ErrorCode.INVALID_PARAM, "步骤名称不能为空: #" + sort);
        }
        if (name.length() > MAX_NAME_LENGTH) {
            throw new BizException(ErrorCode.INVALID_PARAM, "步骤名称不能超过 100 个字符: #" + sort);
        }

        String locatorType = null;
        String locatorValue = null;
        if (action.requiresLocator()) {
            UiLocator locator = UiLocator.parse(def.locatorType())
                    .orElseThrow(() -> new BizException(ErrorCode.INVALID_PARAM,
                            "步骤「" + name + "」的定位器类型只能是 CSS/XPATH/TEXT/TEST_ID"));
            locatorValue = trim(def.locatorValue());
            if (locatorValue.isEmpty()) {
                throw new BizException(ErrorCode.INVALID_PARAM, "步骤「" + name + "」缺少定位器值");
            }
            if (locatorValue.length() > MAX_LOCATOR_LENGTH) {
                throw new BizException(ErrorCode.INVALID_PARAM, "步骤「" + name + "」的定位器值不能超过 500 个字符");
            }
            locatorType = locator.name();
        }

        String input = def.inputValue() == null ? "" : def.inputValue();
        if (action.requiresInput() && input.isBlank()) {
            throw new BizException(ErrorCode.INVALID_PARAM, "步骤「" + name + "」缺少输入值");
        }
        if (input.length() > MAX_INPUT_LENGTH) {
            throw new BizException(ErrorCode.INVALID_PARAM, "步骤「" + name + "」的输入值不能超过 2000 个字符");
        }

        if (action == UiAction.NAVIGATE) {
            UiTargetValidator.checkNavigationUrl(input, ctx.variables());
        }
        if (action.isAgent()) {
            checkAgentParams(name, input, ctx);
        }

        Integer timeout = def.timeoutMs();
        if (timeout != null) {
            if (timeout < UiProperties.MIN_TIMEOUT_MS || timeout > ctx.maxTimeoutMs()) {
                throw new BizException(ErrorCode.INVALID_PARAM,
                        "步骤「" + name + "」的超时必须在 1000~" + ctx.maxTimeoutMs() + " 毫秒之间");
            }
        }
        return new Normalized(action, name, locatorType, locatorValue, trimToNull(input), timeout,
                def.isScreenshot(), def.isEnabled());
    }

    /** AI 指令里的 {参数} 必须是已定义变量（用例变量、环境变量或内置变量）。 */
    private static void checkAgentParams(String stepName, String instruction, Context ctx) {
        if (!ctx.variablesKnown()) {
            return;
        }
        for (String param : E2eSpecGenerator.agentParams(instruction)) {
            if (!ctx.variableKnown(param)) {
                throw new BizException(ErrorCode.INVALID_PARAM,
                        "步骤「" + stepName + "」的 AI 指令引用了未定义的变量: {" + param + "}");
            }
        }
    }

    /** 校验用例变量：名合法、值 ≤2000、序列化后不超过上限。 */
    public static void validateVariables(Map<String, String> variables, int maxBytes) {
        if (variables == null) {
            return;
        }
        for (Map.Entry<String, String> entry : variables.entrySet()) {
            String name = entry.getKey();
            if (name != null && BUILTIN_VARIABLES.contains(name)) {
                throw new BizException(ErrorCode.INVALID_PARAM, "变量名与内置变量冲突: " + name);
            }
            if (name == null || !VAR_NAME.matcher(name).matches()) {
                throw new BizException(ErrorCode.INVALID_PARAM, "变量名不合法: " + name);
            }
            String value = entry.getValue();
            if (value != null && value.length() > 2000) {
                throw new BizException(ErrorCode.INVALID_PARAM, "变量 " + name + " 的值不能超过 2000 个字符");
            }
        }
        int bytes = io.venus.common.util.JsonUtils.toJson(variables).getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
        if (bytes > maxBytes) {
            throw new BizException(ErrorCode.INVALID_PARAM,
                    "用例变量序列化后 " + bytes + " 字节，超过上限 " + maxBytes + " 字节");
        }
    }

    private static String trim(String value) {
        return value == null ? "" : value.trim();
    }

    private static String trimToNull(String value) {
        String v = trim(value);
        return v.isEmpty() ? null : v;
    }
}
