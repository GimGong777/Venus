package io.venus.execution.dto;

import java.util.Map;

/** 实际收到的响应。truncated 表示 body 相对读取到的原文是否被截断。 */
public record ResponseData(Integer status, Map<String, String> headers, String body, boolean truncated) {
}
