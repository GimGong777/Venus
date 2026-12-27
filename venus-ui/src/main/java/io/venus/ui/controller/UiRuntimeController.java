package io.venus.ui.controller;

import io.venus.common.api.Result;
import io.venus.ui.dto.RuntimeStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import io.venus.ui.service.UiRuntimeService;

@RestController
public class UiRuntimeController {

    private final UiRuntimeService uiRuntimeService;

    public UiRuntimeController(UiRuntimeService uiRuntimeService) {
        this.uiRuntimeService = uiRuntimeService;
    }

    /** Node / e2e / 浏览器内核 / 模型的就绪状态；前端据此提示安装步骤并禁用“调试”。 */
    @GetMapping("/api/ui/runtime-status")
    public Result<RuntimeStatus> status() {
        return Result.ok(uiRuntimeService.status());
    }
}
