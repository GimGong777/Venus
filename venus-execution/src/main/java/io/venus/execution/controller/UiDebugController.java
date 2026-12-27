package io.venus.execution.controller;

import io.venus.common.api.Result;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import io.venus.execution.dto.UiDebugRequest;
import io.venus.execution.dto.UiDebugResultDTO;
import io.venus.execution.service.UiDebugService;

@RestController
public class UiDebugController {

    private final UiDebugService uiDebugService;

    public UiDebugController(UiDebugService uiDebugService) {
        this.uiDebugService = uiDebugService;
    }

    /** UI 用例单次执行（已保存或未保存的内容），同步返回步骤结果与截图，不落库。 */
    @PostMapping("/api/projects/{pid}/ui-debug")
    public Result<UiDebugResultDTO> debug(@PathVariable String pid, @Valid @RequestBody UiDebugRequest req) {
        return Result.ok(uiDebugService.execute(pid, req));
    }
}
