package io.venus.execution.controller;

import io.venus.common.api.Result;
import io.venus.execution.dto.StepResult;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import io.venus.execution.dto.ApiDebugRequest;
import io.venus.execution.service.DebugService;

@RestController
public class DebugController {

    private final DebugService debugService;

    public DebugController(DebugService debugService) {
        this.debugService = debugService;
    }

    /** 接口单次执行（已保存或未保存的内容），同步返回，不落库。 */
    @PostMapping("/api/projects/{pid}/debug")
    public Result<StepResult> debug(@PathVariable String pid, @Valid @RequestBody ApiDebugRequest req) {
        return Result.ok(debugService.execute(pid, req));
    }
}
