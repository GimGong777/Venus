package io.venus.execution.controller;

import io.venus.common.api.IdResponse;
import io.venus.common.api.PageQuery;
import io.venus.common.api.PageResult;
import io.venus.common.api.Result;
import io.venus.execution.dto.TaskReportDTO;
import io.venus.execution.service.ReportService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import io.venus.execution.dto.ExecTaskCreateRequest;
import io.venus.execution.dto.ExecTaskDTO;
import io.venus.execution.service.ExecTaskService;

@RestController
public class ExecTaskController {

    private final ExecTaskService execTaskService;
    private final ReportService reportService;

    public ExecTaskController(ExecTaskService execTaskService, ReportService reportService) {
        this.execTaskService = execTaskService;
        this.reportService = reportService;
    }

    @PostMapping("/api/projects/{pid}/exec-tasks")
    public Result<IdResponse> create(@PathVariable String pid, @Valid @RequestBody ExecTaskCreateRequest req) {
        return Result.ok(IdResponse.of(execTaskService.create(pid, req)));
    }

    @GetMapping("/api/projects/{pid}/exec-tasks")
    public Result<PageResult<ExecTaskDTO>> page(@PathVariable String pid,
                                                 @RequestParam(required = false) Integer page,
                                                 @RequestParam(required = false) Integer pageSize) {
        return Result.ok(execTaskService.page(pid, PageQuery.of(page, pageSize, null)));
    }

    @GetMapping("/api/exec-tasks/{taskId}")
    public Result<ExecTaskDTO> get(@PathVariable String taskId) {
        return Result.ok(execTaskService.get(taskId));
    }

    @PostMapping("/api/exec-tasks/{taskId}/stop")
    public Result<Void> stop(@PathVariable String taskId) {
        execTaskService.requestStop(taskId);
        return Result.ok();
    }

    @GetMapping("/api/exec-tasks/{taskId}/report")
    public Result<TaskReportDTO> report(@PathVariable String taskId) {
        return Result.ok(reportService.taskReport(taskId));
    }
}
