package io.venus.ui.dto;

/** 运行时单项检查：status 取 pass / warn / fail。 */
public record RuntimeCheck(String id, String label, String status, String message) {
}
