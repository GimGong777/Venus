package io.venus.api.controller;

import io.venus.common.api.IdResponse;
import io.venus.common.api.Result;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import io.venus.api.dto.ScenarioDTO;
import io.venus.api.dto.ScenarioRequest;
import io.venus.api.dto.ScenarioStepRequest;
import io.venus.api.dto.StepOrderRequest;
import io.venus.api.service.ScenarioService;
import io.venus.api.service.ScenarioStepService;

@RestController
public class ScenarioController {

    private final ScenarioService scenarioService;
    private final ScenarioStepService scenarioStepService;

    public ScenarioController(ScenarioService scenarioService, ScenarioStepService scenarioStepService) {
        this.scenarioService = scenarioService;
        this.scenarioStepService = scenarioStepService;
    }

    @GetMapping("/api/projects/{pid}/scenarios")
    public Result<List<ScenarioDTO>> list(@PathVariable String pid) {
        return Result.ok(scenarioService.list(pid));
    }

    @PostMapping("/api/projects/{pid}/scenarios")
    public Result<IdResponse> create(@PathVariable String pid, @Valid @RequestBody ScenarioRequest req) {
        return Result.ok(IdResponse.of(scenarioService.create(pid, req)));
    }

    @GetMapping("/api/scenarios/{id}")
    public Result<ScenarioDTO> get(@PathVariable String id) {
        return Result.ok(scenarioService.get(id));
    }

    @PutMapping("/api/scenarios/{id}")
    public Result<Void> update(@PathVariable String id, @Valid @RequestBody ScenarioRequest req) {
        scenarioService.update(id, req);
        return Result.ok();
    }

    @DeleteMapping("/api/scenarios/{id}")
    public Result<Void> delete(@PathVariable String id) {
        scenarioService.delete(id);
        return Result.ok();
    }

    @PostMapping("/api/scenarios/{id}/steps")
    public Result<IdResponse> addStep(@PathVariable String id, @Valid @RequestBody ScenarioStepRequest req) {
        return Result.ok(IdResponse.of(scenarioStepService.add(id, req)));
    }

    @PutMapping("/api/scenarios/{id}/steps/order")
    public Result<Void> reorder(@PathVariable String id, @Valid @RequestBody StepOrderRequest req) {
        scenarioStepService.reorder(id, req.stepIds());
        return Result.ok();
    }

    @PutMapping("/api/scenarios/{id}/steps/{stepId}")
    public Result<Void> updateStep(@PathVariable String id, @PathVariable String stepId,
                                   @Valid @RequestBody ScenarioStepRequest req) {
        scenarioStepService.update(id, stepId, req);
        return Result.ok();
    }

    @DeleteMapping("/api/scenarios/{id}/steps/{stepId}")
    public Result<Void> deleteStep(@PathVariable String id, @PathVariable String stepId) {
        scenarioStepService.delete(id, stepId);
        return Result.ok();
    }
}
