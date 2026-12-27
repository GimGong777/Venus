package io.venus.auth.dto;

import io.venus.auth.dto.AuthAccount;

import java.time.OffsetDateTime;

public record LoginResponse(String token, OffsetDateTime expiresAt, AuthAccount user) {
}
