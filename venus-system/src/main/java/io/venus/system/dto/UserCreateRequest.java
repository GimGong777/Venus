package io.venus.system.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record UserCreateRequest(
        @NotBlank
        @Pattern(regexp = "^[A-Za-z0-9_.-]{2,50}$", message = "只能包含字母、数字、_ . -，长度 2~50")
        String username,
        @NotBlank
        @Size(min = 6, max = 64, message = "长度 6~64")
        String password,
        @NotBlank
        @Size(max = 50)
        String displayName,
        @Size(max = 100)
        @Email
        String email,
        /** 为空视为 false。 */
        Boolean systemAdmin) {
}
