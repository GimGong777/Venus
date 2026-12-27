package io.venus.common.util;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** 平台自用的 JSON 工具（REST 层用的是 Spring 配置的 ObjectMapper）。 */
public final class JsonUtils {

    public static final ObjectMapper MAPPER = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);

    private JsonUtils() {
    }

    public static String toJson(Object value) {
        try {
            return MAPPER.writeValueAsString(value);
        } catch (Exception e) {
            throw new IllegalStateException("JSON 序列化失败", e);
        }
    }

    /** 序列化为 JSON 字符串字面量（带引号），用于把用户输入安全地嵌入生成代码。 */
    public static String toJsonLiteral(String value) {
        return toJson(value);
    }

    public static <T> T parse(String json, Class<T> type) {
        try {
            return json == null || json.isBlank() ? null : MAPPER.readValue(json, type);
        } catch (Exception e) {
            throw new IllegalArgumentException("JSON 解析失败: " + e.getMessage(), e);
        }
    }

    public static <T> T parse(String json, TypeReference<T> type) {
        try {
            return json == null || json.isBlank() ? null : MAPPER.readValue(json, type);
        } catch (Exception e) {
            throw new IllegalArgumentException("JSON 解析失败: " + e.getMessage(), e);
        }
    }

    public static JsonNode readTree(String json) {
        try {
            return MAPPER.readTree(json);
        } catch (Exception e) {
            throw new IllegalArgumentException("JSON 解析失败: " + e.getMessage(), e);
        }
    }

    public static List<String> toList(String json) {
        List<String> list = parse(json, new TypeReference<List<String>>() {
        });
        return list == null ? new ArrayList<>() : list;
    }

    public static Map<String, String> toMap(String json) {
        Map<String, String> map = parse(json, new TypeReference<Map<String, String>>() {
        });
        return map == null ? Map.of() : map;
    }
}
