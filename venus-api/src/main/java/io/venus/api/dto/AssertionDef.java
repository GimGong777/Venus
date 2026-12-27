package io.venus.api.dto;

import java.util.Map;
import java.util.Set;

/** 断言定义：type / expression / operator / expected，具体取值见详细设计 8.7。 */
public record AssertionDef(String type, String expression, String operator, String expected) {

    public static final String STATUS_CODE = "STATUS_CODE";
    public static final String JSON_PATH = "JSON_PATH";
    public static final String BODY_CONTAINS = "BODY_CONTAINS";
    public static final String HEADER = "HEADER";
    public static final String RESPONSE_TIME = "RESPONSE_TIME";

    /** 需要 expression 的类型。 */
    private static final Set<String> WITH_EXPRESSION = Set.of(JSON_PATH, HEADER);

    /** 各类型允许的操作符。 */
    private static final Map<String, Set<String>> OPERATORS = Map.of(
            STATUS_CODE, Set.of("EQ", "NE"),
            JSON_PATH, Set.of("EQ", "NE", "CONTAINS", "EXISTS", "GT", "LT", "REGEX"),
            BODY_CONTAINS, Set.of("CONTAINS", "NOT_CONTAINS"),
            HEADER, Set.of("EQ", "CONTAINS", "EXISTS"),
            RESPONSE_TIME, Set.of("LT", "GT"));

    public static boolean isKnownType(String type) {
        return type != null && OPERATORS.containsKey(type);
    }

    public static boolean supports(String type, String operator) {
        Set<String> operators = type == null ? null : OPERATORS.get(type);
        return operators != null && operator != null && operators.contains(operator);
    }

    public static boolean needsExpression(String type) {
        return type != null && WITH_EXPRESSION.contains(type);
    }
}
