package io.venus.system.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** systemAdmin / enable 为空表示保持原值。 */
public record UserUpdateRequest(
        @NotBlank
        @Size(max = 50)
        String displayName,
        @Size(max = 100)
        @Email
        String email,
        Boolean systemAdmin,
        Boolean enable) {
}
