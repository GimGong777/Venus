package io.venus.execution.controller;

import io.venus.common.api.PageResult;
import io.venus.common.api.Result;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import io.venus.execution.dto.ReportDTO;
import io.venus.execution.dto.ReportStepDTO;
import io.venus.execution.service.ReportService;

@RestController
public class ReportController {

    private final ReportService reportService;

    public ReportController(ReportService reportService) {
        this.reportService = reportService;
    }

    @GetMapping("/api/reports/{reportId}")
    public Result<ReportDTO> get(@PathVariable String reportId) {
        return Result.ok(reportService.get(reportId));
    }

    /** 步骤明细分页；报告页一次取 200 条。 */
    @GetMapping("/api/reports/{reportId}/steps")
    public Result<PageResult<ReportStepDTO>> steps(@PathVariable String reportId,
                                                    @RequestParam(required = false) Integer page,
                                                    @RequestParam(required = false) Integer pageSize) {
        return Result.ok(reportService.steps(reportId, page, pageSize));
    }

    /** 截图不静态暴露，只经这个鉴权接口读取。 */
    @GetMapping("/api/reports/{reportId}/screenshots/{stepId}")
    public ResponseEntity<byte[]> screenshot(@PathVariable String reportId, @PathVariable String stepId) {
        byte[] png = reportService.screenshot(reportId, stepId);
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_PNG)
                .cacheControl(CacheControl.maxAge(Duration.ofHours(1)).cachePrivate())
                .body(png);
    }
}
