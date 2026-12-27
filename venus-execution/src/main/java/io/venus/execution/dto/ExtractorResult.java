package io.venus.execution.dto;

/** 单条提取器的提取结果；required=false 且无结果时 success 仍为 true。 */
public record ExtractorResult(String name, String value, boolean success, String message) {
}
