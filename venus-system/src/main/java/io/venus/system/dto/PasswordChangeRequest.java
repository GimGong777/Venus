package io.venus.system.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PasswordChangeRequest(
        @NotBlank
        @Size(min = 6, max = 64, message = "长度 6~64")
        String newPassword) {
}
