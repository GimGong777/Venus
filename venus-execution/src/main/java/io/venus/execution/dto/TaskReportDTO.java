package io.venus.execution.dto;

import java.util.List;
import io.venus.execution.entity.po.ExecReportPO;

/** 任务汇总报告：任务级统计 + 各任务项报告摘要。 */
public record TaskReportDTO(
        String taskId,
        String taskName,
        String status,
        Integer total,
        Integer success,
        Integer failed,
        Integer assertionCount,
        Integer assertionSuccessCount,
        List<ReportSummaryDTO> reports) {

    /** 任务项报告摘要。 */
    public record ReportSummaryDTO(
            String reportId,
            String name,
            String resourceType,
            String status,
            Integer requestCount,
            Integer successCount,
            Integer failedCount,
            Integer assertionCount,
            Integer assertionSuccessCount,
            Long durationMs,
            String message) {

        public static ReportSummaryDTO of(ExecReportPO r) {
            return new ReportSummaryDTO(r.getId(), r.getName(), r.getResourceType(), r.getStatus(),
                    r.getRequestCount(), r.getSuccessCount(), r.getFailedCount(), r.getAssertionCount(),
                    r.getAssertionSuccessCount(), r.getDurationMs(), r.getMessage());
        }
    }
}
