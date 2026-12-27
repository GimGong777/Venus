package io.venus.auth.service;

import io.venus.auth.dto.AuthAccount;
import io.venus.auth.security.JwtService;
import io.venus.auth.security.LoginUser;
import io.venus.auth.spi.UserAccountPort;
import io.venus.common.error.BizException;
import io.venus.common.error.ErrorCode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.UUID;
import io.venus.auth.dto.LoginRequest;
import io.venus.auth.dto.LoginResponse;

/** 登录与当前用户：校验用户名/密码与账号状态，签发 Token。 */
@Service
public class AuthService {

    private final UserAccountPort userAccountPort;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    /** 用户不存在时也做一次 BCrypt 比较，避免通过响应时间枚举用户名。 */
    private final String dummyHash;

    @Value("${spring.jackson.time-zone:Asia/Shanghai}")
    private String timeZone;

    public AuthService(UserAccountPort userAccountPort, PasswordEncoder passwordEncoder, JwtService jwtService) {
        this.userAccountPort = userAccountPort;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.dummyHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    public LoginResponse login(LoginRequest req) {
        AuthAccount user = userAccountPort.findByUsername(req.username().trim()).orElse(null);
        boolean matched = passwordEncoder.matches(req.password(), user == null ? dummyHash : user.passwordHash());
        // 用户不存在与密码错误统一返回 2001，避免枚举
        if (user == null || !matched) {
            throw new BizException(ErrorCode.LOGIN_FAILED);
        }
        if (!Boolean.TRUE.equals(user.enable())) {
            throw new BizException(ErrorCode.USER_DISABLED);
        }
        String token = jwtService.issue(new LoginUser(user.id(), user.username(),
                Boolean.TRUE.equals(user.systemAdmin())));
        OffsetDateTime expiresAt = OffsetDateTime.ofInstant(jwtService.expiresAt(), ZoneId.of(timeZone));
        return new LoginResponse(token, expiresAt, user.withoutPassword());
    }

    /** 当前登录用户的最新资料；用户已不存在或被禁用时视为未登录。 */
    public AuthAccount current(String userId) {
        if (userId == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED);
        }
        AuthAccount user = userAccountPort.findById(userId).orElse(null);
        if (user == null || !Boolean.TRUE.equals(user.enable())) {
            throw new BizException(ErrorCode.UNAUTHORIZED);
        }
        return user.withoutPassword();
    }
}
