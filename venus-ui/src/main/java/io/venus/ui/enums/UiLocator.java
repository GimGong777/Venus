package io.venus.ui.enums;

import java.util.Locale;
import java.util.Optional;

/** 定位器类型。 */
public enum UiLocator {

    CSS,
    XPATH,
    TEXT,
    TEST_ID;

    public static Optional<UiLocator> parse(String value) {
        if (value == null || value.isBlank()) {
            return Optional.empty();
        }
        String v = value.trim().toUpperCase(Locale.ROOT);
        for (UiLocator locator : values()) {
            if (locator.name().equals(v)) {
                return Optional.of(locator);
            }
        }
        return Optional.empty();
    }
}
