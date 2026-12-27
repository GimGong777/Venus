package io.venus.execution.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.Valid;

/**
 * UI 用例单次执行请求。uiCaseId 与 case 二选一；environmentId 为空时取用例自身的默认环境。
 */
public record UiDebugRequest(String environmentId, String uiCaseId, @JsonProperty("case") @Valid UiDebugCase draft) {
}
