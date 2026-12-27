package io.venus.execution.dto;

import java.time.LocalDateTime;
import io.venus.execution.entity.po.ExecReportPO;

public record ReportDTO(
        String id,
        String taskId,
        String taskItemId,
        String projectId,
        String resourceType,
        String resourceId,
        String name,
        String status,
        Integer requestCount,
        Integer successCount,
        Integer failedCount,
        Integer assertionCount,
        Integer assertionSuccessCount,
        Long durationMs,
        LocalDateTime startTime,
        LocalDateTime endTime,
        String message,
        LocalDateTime createTime) {

    public static ReportDTO of(ExecReportPO r) {
        return new ReportDTO(r.getId(), r.getTaskId(), r.getTaskItemId(), r.getProjectId(), r.getResourceType(),
                r.getResourceId(), r.getName(), r.getStatus(), r.getRequestCount(), r.getSuccessCount(),
                r.getFailedCount(), r.getAssertionCount(), r.getAssertionSuccessCount(), r.getDurationMs(),
                r.getStartTime(), r.getEndTime(), r.getMessage(), r.getCreateTime());
    }
}
