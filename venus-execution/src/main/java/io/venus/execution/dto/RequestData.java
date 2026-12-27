package io.venus.execution.dto;

import java.util.Map;

/** 实际发出的请求。 */
public record RequestData(String method, String url, Map<String, String> headers, String body) {
}
