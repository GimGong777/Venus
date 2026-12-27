package io.venus.system.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 创建与更新项目共用；enable 为空表示保持原值（创建时默认启用）。 */
public record ProjectRequest(
        @NotBlank
        @Size(max = 100)
        String name,
        @Size(max = 500)
        String description,
        Boolean enable) {
}
