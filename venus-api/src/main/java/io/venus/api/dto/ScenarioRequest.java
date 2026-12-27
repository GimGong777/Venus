package io.venus.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.Map;

/** 创建与更新场景共用；failureStrategy 为空取 STOP。 */
public record ScenarioRequest(
        @NotBlank
        @Size(max = 100)
        String name,
        @Size(max = 1000)
        String description,
        String environmentId,
        @Size(max = 100, message = "最多 100 个变量")
        Map<String, String> variables,
        String failureStrategy) {
}
