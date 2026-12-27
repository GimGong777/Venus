package io.venus.execution.engine;

import io.venus.api.dto.AssertionDef;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import io.venus.execution.dto.AssertionResult;
import io.venus.execution.dto.ResponseData;

/**
 * 断言引擎（规则见详细设计 8.7）。EQ/NE 先按字符串比较，两侧都是数字时按数值比较；
 * GT/LT 只做数值比较，解析失败即判定失败；任一断言失败则步骤 FAILED。
 */
@Component
public class AssertionEngine {

    private static final int ACTUAL_MAX = 200;

    public List<AssertionResult> evaluate(ResponseData resp, long durationMs, List<AssertionDef> defs) {
        if (defs == null || defs.isEmpty()) {
            return List.of();
        }
        List<AssertionResult> results = new ArrayList<>(defs.size());
        for (AssertionDef def : defs) {
            if (def != null) {
                results.add(evaluateOne(resp, durationMs, def));
            }
        }
        return results;
    }

    private AssertionResult evaluateOne(ResponseData resp, long durationMs, AssertionDef def) {
        String type = upper(def.type());
        String operator = upper(def.operator());
        String expected = def.expected();
        String actual;
        boolean exists;
        String missing = null;
        switch (type) {
            case AssertionDef.STATUS_CODE -> {
                exists = resp.status() != null;
                actual = exists ? String.valueOf(resp.status()) : null;
                missing = "没有收到响应";
            }
            case AssertionDef.JSON_PATH -> {
                Object value = JsonPathSupport.read(resp.body(), def.expression());
                exists = value != JsonPathSupport.NO_VALUE;
                actual = exists ? JsonPathSupport.stringify(value) : null;
                missing = "JSONPath 无结果: " + def.expression();
            }
            case AssertionDef.BODY_CONTAINS -> {
                actual = resp.body();
                exists = actual != null;
                missing = "响应体为空";
            }
            case AssertionDef.HEADER -> {
                actual = headerOf(resp.headers(), def.expression());
                exists = actual != null;
                missing = "响应头不存在: " + def.expression();
            }
            case AssertionDef.RESPONSE_TIME -> {
                actual = String.valueOf(durationMs);
                exists = true;
            }
            default -> {
                return AssertionResult.fail(type, operator, expected, null, "不支持的断言类型: " + type);
            }
        }
        if ("EXISTS".equals(operator)) {
            return exists ? AssertionResult.pass(type, operator, expected, brief(actual))
                    : AssertionResult.fail(type, operator, expected, null, missing);
        }
        if (!exists) {
            return AssertionResult.fail(type, operator, expected, null, missing);
        }
        // 保存时已校验过类型与操作符的搭配，这里兜底
        if (!AssertionDef.supports(type, operator)) {
            return AssertionResult.fail(type, operator, expected, brief(actual),
                    "操作符不适用于该断言类型: " + type + " / " + operator);
        }
        boolean passed;
        String message;
        switch (operator) {
            case "EQ" -> {
                passed = equals(actual, expected);
                message = AssertionDef.STATUS_CODE.equals(type)
                        ? "状态码期望 " + expected + "，实际 " + actual
                        : label(type, def) + "期望等于 [" + expected + "]，实际 [" + brief(actual) + "]";
            }
            case "NE" -> {
                passed = !equals(actual, expected);
                message = label(type, def) + "期望不等于 [" + expected + "]";
            }
            case "CONTAINS" -> {
                passed = actual.contains(nvl(expected));
                message = label(type, def) + "未包含 [" + expected + "]";
            }
            case "NOT_CONTAINS" -> {
                passed = !actual.contains(nvl(expected));
                message = label(type, def) + "不应包含 [" + expected + "]";
            }
            case "GT" -> {
                BigDecimal a = number(actual);
                BigDecimal e = number(expected);
                passed = a != null && e != null && a.compareTo(e) > 0;
                message = label(type, def) + "期望大于 [" + expected + "]，实际 [" + brief(actual) + "]";
            }
            case "LT" -> {
                BigDecimal a = number(actual);
                BigDecimal e = number(expected);
                passed = a != null && e != null && a.compareTo(e) < 0;
                message = label(type, def) + "期望小于 [" + expected + "]，实际 [" + brief(actual) + "]";
            }
            case "REGEX" -> {
                passed = matches(actual, expected);
                message = label(type, def) + "未匹配正则 [" + expected + "]";
            }
            default -> {
                return AssertionResult.fail(type, operator, expected, brief(actual), "不支持的操作符: " + operator);
            }
        }
        return passed ? AssertionResult.pass(type, operator, expected, brief(actual))
                : AssertionResult.fail(type, operator, expected, brief(actual), message);
    }

    static boolean equals(String actual, String expected) {
        String a = nvl(actual);
        String e = nvl(expected);
        if (a.equals(e)) {
            return true;
        }
        BigDecimal x = number(a);
        BigDecimal y = number(e);
        return x != null && y != null && x.compareTo(y) == 0;
    }

    /** 解析失败返回 null。 */
    static BigDecimal number(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        try {
            return new BigDecimal(text.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static boolean matches(String actual, String expected) {
        try {
            return Pattern.compile(nvl(expected)).matcher(nvl(actual)).find();
        } catch (PatternSyntaxException e) {
            return false;
        }
    }

    static String headerOf(Map<String, String> headers, String name) {
        if (headers == null || name == null || name.isBlank()) {
            return null;
        }
        for (Map.Entry<String, String> entry : headers.entrySet()) {
            if (entry.getKey() != null && entry.getKey().equalsIgnoreCase(name.trim())) {
                return entry.getValue();
            }
        }
        return null;
    }

    private static String label(String type, AssertionDef def) {
        return switch (type) {
            case AssertionDef.JSON_PATH -> "JSONPath " + def.expression() + " ";
            case AssertionDef.HEADER -> "响应头 " + def.expression() + " ";
            case AssertionDef.BODY_CONTAINS -> "响应体";
            case AssertionDef.RESPONSE_TIME -> "响应耗时(ms) ";
            default -> "";
        };
    }

    private static String brief(String actual) {
        return abbreviate(nvl(actual), ACTUAL_MAX);
    }

    static String abbreviate(String text, int max) {
        if (text == null || text.length() <= max) {
            return text;
        }
        return text.substring(0, max) + "...";
    }

    private static String nvl(String value) {
        return value == null ? "" : value;
    }

    private static String upper(String value) {
        return value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
    }
}
