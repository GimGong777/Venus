package io.venus.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.Map;

/** type=API 时 apiId 必填；type=DELAY 时 delayMs 取 1~60000；enable 为空视为启用。 */
public record ScenarioStepRequest(
        @NotBlank
        @Size(max = 100)
        String name,
        @NotBlank
        String type,
        String apiId,
        Integer delayMs,
        @Size(max = 100, message = "最多 100 个变量")
        Map<String, String> variables,
        Boolean enable) {
}
