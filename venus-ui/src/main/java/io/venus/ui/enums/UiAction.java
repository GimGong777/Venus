package io.venus.ui.enums;

import java.util.Locale;
import java.util.Optional;

/** UI 步骤动作。确定性步骤 12 种 + AI 步骤 3 种（AGENT_*，需 venus.ui.agent.enabled=true）。 */
public enum UiAction {

    NAVIGATE(false, false, true),
    CLICK(false, true, false),
    FILL(false, true, true),
    SELECT(false, true, true),
    PRESS(false, true, true),
    WAIT(false, false, false),
    WAIT_FOR(false, true, false),
    ASSERT_TEXT(false, true, true),
    ASSERT_VISIBLE(false, true, false),
    ASSERT_URL(false, false, true),
    ASSERT_TITLE(false, false, true),
    SCREENSHOT(false, false, false),
    AGENT_ACT(true, false, true),
    AGENT_ASSERT(true, false, true),
    AGENT_WAIT(true, false, true);

    private final boolean agent;
    private final boolean locator;
    private final boolean input;

    UiAction(boolean agent, boolean locator, boolean input) {
        this.agent = agent;
        this.locator = locator;
        this.input = input;
    }

    /** AI 步骤：AGENT_ACT / AGENT_ASSERT / AGENT_WAIT。 */
    public boolean isAgent() {
        return agent;
    }

    /** 精确断言步骤：ASSERT_TEXT / ASSERT_VISIBLE / ASSERT_URL / ASSERT_TITLE。 */
    public boolean isAssert() {
        return name().startsWith("ASSERT_");
    }

    /** 必须带定位器。 */
    public boolean requiresLocator() {
        return locator;
    }

    /** 必须填 inputValue。 */
    public boolean requiresInput() {
        return input;
    }

    /** 大小写不敏感；未知动作返回空。 */
    public static Optional<UiAction> parse(String value) {
        if (value == null || value.isBlank()) {
            return Optional.empty();
        }
        String v = value.trim().toUpperCase(Locale.ROOT);
        for (UiAction action : values()) {
            if (action.name().equals(v)) {
                return Optional.of(action);
            }
        }
        return Optional.empty();
    }
}
