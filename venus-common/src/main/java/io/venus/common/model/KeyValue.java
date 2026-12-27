package io.venus.common.model;

/** Header / Query 键值对。 */
public record KeyValue(String key, String value, Boolean enabled) {

    public static KeyValue of(String key, String value, boolean enabled) {
        return new KeyValue(key, value, enabled);
    }

    /** 未显式给出 enabled 时视为启用。 */
    public boolean isEnabled() {
        return enabled == null || enabled;
    }
}
