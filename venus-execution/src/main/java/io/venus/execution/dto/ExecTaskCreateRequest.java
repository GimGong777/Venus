package io.venus.execution.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

public record ExecTaskCreateRequest(
        @NotBlank
        @Size(max = 100)
        String name,
        @NotBlank
        String environmentId,
        /** 任一项失败即停止后续任务项；为空视为 false。 */
        Boolean stopOnFailure,
        @NotEmpty(message = "执行项不能为空")
        List<@Valid ExecTaskItemRequest> items) {
}
