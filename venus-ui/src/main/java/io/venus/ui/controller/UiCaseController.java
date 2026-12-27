package io.venus.ui.controller;

import io.venus.common.api.IdResponse;
import io.venus.common.api.PageQuery;
import io.venus.common.api.PageResult;
import io.venus.common.api.Result;
import io.venus.ui.dto.StepOrderRequest;
import io.venus.ui.dto.UiStepDef;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import io.venus.ui.dto.UiCaseDTO;
import io.venus.ui.dto.UiCaseRequest;
import io.venus.ui.service.UiCaseService;
import io.venus.ui.service.UiCaseStepService;

@RestController
public class UiCaseController {

    private final UiCaseService uiCaseService;
    private final UiCaseStepService uiCaseStepService;

    public UiCaseController(UiCaseService uiCaseService, UiCaseStepService uiCaseStepService) {
        this.uiCaseService = uiCaseService;
        this.uiCaseStepService = uiCaseStepService;
    }

    @GetMapping("/api/projects/{pid}/ui-cases")
    public Result<PageResult<UiCaseDTO>> page(@PathVariable String pid,
                                              @RequestParam(required = false) Integer page,
                                              @RequestParam(required = false) Integer pageSize,
                                              @RequestParam(required = false) String keyword) {
        return Result.ok(uiCaseService.page(pid, PageQuery.of(page, pageSize, keyword)));
    }

    @PostMapping("/api/projects/{pid}/ui-cases")
    public Result<IdResponse> create(@PathVariable String pid, @Valid @RequestBody UiCaseRequest req) {
        return Result.ok(IdResponse.of(uiCaseService.create(pid, req)));
    }

    @GetMapping("/api/ui-cases/{id}")
    public Result<UiCaseDTO> get(@PathVariable String id) {
        return Result.ok(uiCaseService.get(id));
    }

    @PutMapping("/api/ui-cases/{id}")
    public Result<Void> update(@PathVariable String id, @Valid @RequestBody UiCaseRequest req) {
        uiCaseService.update(id, req);
        return Result.ok();
    }

    @DeleteMapping("/api/ui-cases/{id}")
    public Result<Void> delete(@PathVariable String id) {
        uiCaseService.delete(id);
        return Result.ok();
    }

    @PostMapping("/api/ui-cases/{id}/steps")
    public Result<IdResponse> addStep(@PathVariable String id, @Valid @RequestBody UiStepDef req) {
        return Result.ok(IdResponse.of(uiCaseStepService.add(id, req)));
    }

    @PutMapping("/api/ui-cases/{id}/steps/order")
    public Result<Void> reorder(@PathVariable String id, @Valid @RequestBody StepOrderRequest req) {
        uiCaseStepService.reorder(id, req.stepIds());
        return Result.ok();
    }

    @PutMapping("/api/ui-cases/{id}/steps/{stepId}")
    public Result<Void> updateStep(@PathVariable String id, @PathVariable String stepId,
                                   @Valid @RequestBody UiStepDef req) {
        uiCaseStepService.update(id, stepId, req);
        return Result.ok();
    }

    @DeleteMapping("/api/ui-cases/{id}/steps/{stepId}")
    public Result<Void> deleteStep(@PathVariable String id, @PathVariable String stepId) {
        uiCaseStepService.delete(id, stepId);
        return Result.ok();
    }
}
