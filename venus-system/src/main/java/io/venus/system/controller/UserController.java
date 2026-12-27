package io.venus.system.controller;

import io.venus.common.api.IdResponse;
import io.venus.common.api.Result;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import io.venus.system.dto.PasswordChangeRequest;
import io.venus.system.dto.UserCreateRequest;
import io.venus.system.dto.UserDTO;
import io.venus.system.dto.UserUpdateRequest;
import io.venus.system.service.UserService;

/** 仅系统管理员可访问（SecurityConfig）；改密码接口本人可用。 */
@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping
    public Result<List<UserDTO>> list(@RequestParam(required = false) String keyword) {
        return Result.ok(userService.list(keyword));
    }

    @PostMapping
    public Result<IdResponse> create(@Valid @RequestBody UserCreateRequest req) {
        return Result.ok(IdResponse.of(userService.create(req)));
    }

    @PutMapping("/{id}")
    public Result<Void> update(@PathVariable String id, @Valid @RequestBody UserUpdateRequest req) {
        userService.update(id, req);
        return Result.ok();
    }

    @PutMapping("/{id}/password")
    public Result<Void> changePassword(@PathVariable String id, @Valid @RequestBody PasswordChangeRequest req) {
        userService.changePassword(id, req.newPassword());
        return Result.ok();
    }
}
