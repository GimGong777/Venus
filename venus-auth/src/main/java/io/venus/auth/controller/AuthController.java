package io.venus.auth.controller;

import io.venus.auth.dto.AuthAccount;
import io.venus.auth.security.CurrentUser;
import io.venus.common.api.Result;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import io.venus.auth.dto.LoginRequest;
import io.venus.auth.dto.LoginResponse;
import io.venus.auth.service.AuthService;

/** 认证接口：登录、当前用户、登出。 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/login")
    public Result<LoginResponse> login(@Valid @RequestBody LoginRequest req) {
        return Result.ok(authService.login(req));
    }

    @GetMapping("/me")
    public Result<AuthAccount> me() {
        return Result.ok(authService.current(CurrentUser.id()));
    }

    /** 无状态 Token：服务端无需处理，客户端丢弃 Token 即可。 */
    @PostMapping("/logout")
    public Result<Void> logout() {
        return Result.ok();
    }
}
