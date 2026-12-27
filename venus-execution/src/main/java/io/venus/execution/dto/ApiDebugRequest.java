package io.venus.execution.dto;

import io.venus.api.dto.ApiDefinitionRequest;
import jakarta.validation.Valid;

/**
 * 接口单次执行请求。apiId 与 definition 二选一；environmentId 可空，
 * 为空时接口的 path 必须是完整 URL。
 */
public record ApiDebugRequest(String environmentId, String apiId, @Valid ApiDefinitionRequest definition) {
}
