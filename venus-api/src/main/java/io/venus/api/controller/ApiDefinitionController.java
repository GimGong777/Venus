package io.venus.api.controller;

import io.venus.common.api.IdResponse;
import io.venus.common.api.PageQuery;
import io.venus.common.api.PageResult;
import io.venus.common.api.Result;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import io.venus.api.dto.ApiDefinitionDTO;
import io.venus.api.dto.ApiDefinitionRequest;
import io.venus.api.service.ApiDefinitionService;

@RestController
public class ApiDefinitionController {

    private final ApiDefinitionService apiDefinitionService;

    public ApiDefinitionController(ApiDefinitionService apiDefinitionService) {
        this.apiDefinitionService = apiDefinitionService;
    }

    @GetMapping("/api/projects/{pid}/apis")
    public Result<PageResult<ApiDefinitionDTO>> page(@PathVariable String pid,
                                                      @RequestParam(required = false) Integer page,
                                                      @RequestParam(required = false) Integer pageSize,
                                                      @RequestParam(required = false) String keyword) {
        return Result.ok(apiDefinitionService.page(pid, PageQuery.of(page, pageSize, keyword)));
    }

    @PostMapping("/api/projects/{pid}/apis")
    public Result<IdResponse> create(@PathVariable String pid, @Valid @RequestBody ApiDefinitionRequest req) {
        return Result.ok(IdResponse.of(apiDefinitionService.create(pid, req)));
    }

    @GetMapping("/api/apis/{id}")
    public Result<ApiDefinitionDTO> get(@PathVariable String id) {
        return Result.ok(apiDefinitionService.get(id));
    }

    @PutMapping("/api/apis/{id}")
    public Result<Void> update(@PathVariable String id, @Valid @RequestBody ApiDefinitionRequest req) {
        apiDefinitionService.update(id, req);
        return Result.ok();
    }

    @DeleteMapping("/api/apis/{id}")
    public Result<Void> delete(@PathVariable String id) {
        apiDefinitionService.delete(id);
        return Result.ok();
    }
}
