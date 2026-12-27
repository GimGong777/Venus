package io.venus.system.controller;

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
import io.venus.system.dto.ProjectDTO;
import io.venus.system.dto.ProjectRequest;
import io.venus.system.service.ProjectService;

@RestController
public class ProjectController {

    private final ProjectService projectService;

    public ProjectController(ProjectService projectService) {
        this.projectService = projectService;
    }

    @GetMapping("/api/projects")
    public Result<List<ProjectDTO>> list() {
        return Result.ok(projectService.list());
    }

    @PostMapping("/api/projects")
    public Result<IdResponse> create(@Valid @RequestBody ProjectRequest req) {
        return Result.ok(IdResponse.of(projectService.create(req)));
    }

    @GetMapping("/api/projects/{id}")
    public Result<ProjectDTO> get(@PathVariable String id) {
        return Result.ok(projectService.get(id));
    }

    @PutMapping("/api/projects/{id}")
    public Result<Void> update(@PathVariable String id, @Valid @RequestBody ProjectRequest req) {
        projectService.update(id, req);
        return Result.ok();
    }

    @DeleteMapping("/api/projects/{id}")
    public Result<Void> delete(@PathVariable String id) {
        projectService.delete(id);
        return Result.ok();
    }
}
