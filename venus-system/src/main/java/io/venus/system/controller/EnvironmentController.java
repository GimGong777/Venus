package io.venus.system.controller;

import io.venus.common.api.IdResponse;
import io.venus.common.api.Result;
import io.venus.system.dto.EnvironmentDTO;
import io.venus.system.dto.EnvironmentRequest;
import io.venus.system.service.EnvironmentService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** 全局环境：环境不再与项目关联，所有登录用户可读可管理。 */
@RestController
public class EnvironmentController {

    private final EnvironmentService environmentService;

    public EnvironmentController(EnvironmentService environmentService) {
        this.environmentService = environmentService;
    }

    @GetMapping("/api/environments")
    public Result<List<EnvironmentDTO>> list() {
        return Result.ok(environmentService.list());
    }

    @PostMapping("/api/environments")
    public Result<IdResponse> create(@Valid @RequestBody EnvironmentRequest req) {
        return Result.ok(IdResponse.of(environmentService.create(req)));
    }

    @PutMapping("/api/environments/{id}")
    public Result<Void> update(@PathVariable String id, @Valid @RequestBody EnvironmentRequest req) {
        environmentService.update(id, req);
        return Result.ok();
    }

    @DeleteMapping("/api/environments/{id}")
    public Result<Void> delete(@PathVariable String id) {
        environmentService.delete(id);
        return Result.ok();
    }
}
