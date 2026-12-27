package io.venus.execution.dto;

/** 单条断言的判定结果。 */
public record AssertionResult(String type, String operator, String expected, String actual, boolean passed,
                              String message) {

    public static AssertionResult pass(String type, String operator, String expected, String actual) {
        return new AssertionResult(type, operator, expected, actual, true, null);
    }

    public static AssertionResult fail(String type, String operator, String expected, String actual, String message) {
        return new AssertionResult(type, operator, expected, actual, false, message);
    }
}
