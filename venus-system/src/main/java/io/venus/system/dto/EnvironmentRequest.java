package io.venus.system.dto;

import io.venus.common.model.KeyValue;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.Map;

/** 创建与更新环境共用；enable 为空表示保持原值（创建时默认启用）。 */
public record EnvironmentRequest(
        @NotBlank
        @Size(max = 50)
        String name,
        @NotBlank
        @Size(max = 500)
        String baseUrl,
        @Size(max = 50, message = "最多 50 项")
        List<@Valid KeyValue> headers,
        @Size(max = 200, message = "最多 200 个变量")
        Map<String, String> variables,
        Boolean enable) {
}
