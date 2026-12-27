package io.venus.api.dto;

import java.util.Set;

/** 提取器定义：JSON_PATH / REGEX / HEADER。 */
public record ExtractorDef(String name, String type, String expression, Boolean required) {

    public static final Set<String> TYPES = Set.of("JSON_PATH", "REGEX", "HEADER");

    /** required 未填时视为必填。 */
    public boolean isRequired() {
        return required == null || required;
    }
}
