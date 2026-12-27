package io.venus.execution.engine;

import com.jayway.jsonpath.JsonPath;
import io.venus.common.util.JsonUtils;

import java.util.List;

/** JSONPath 取值（断言与提取共用）。 */
final class JsonPathSupport {

    /** JSONPath 无结果（含表达式非法、响应体不是 JSON）；与 JSON 的 null 区分开。 */
    static final Object NO_VALUE = new Object();

    private JsonPathSupport() {
    }

    static Object read(String body, String expression) {
        if (body == null || body.isBlank() || expression == null || expression.isBlank()) {
            return NO_VALUE;
        }
        try {
            JsonPath path = JsonPath.compile(expression);
            Object value = JsonPath.parse(body).read(path);
            if (!path.isDefinite() && value instanceof List<?> matches) {
                // 不确定路径返回的是匹配列表：取第一个
                return matches.isEmpty() ? NO_VALUE : matches.get(0);
            }
            return value;
        } catch (RuntimeException e) {
            return NO_VALUE;
        }
    }

    /** 取到的值统一转成字符串：字符串原样，数字/布尔按字面，对象/数组按 JSON。 */
    static String stringify(Object value) {
        if (value == null || value == NO_VALUE) {
            return null;
        }
        if (value instanceof String s) {
            return s;
        }
        if (value instanceof Number || value instanceof Boolean) {
            return String.valueOf(value);
        }
        return JsonUtils.toJson(value);
    }
}
