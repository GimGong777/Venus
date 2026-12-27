package io.venus.execution.dto;

import java.time.LocalDateTime;
import io.venus.execution.entity.po.ExecTaskItemPO;

public record ExecTaskItemDTO(
        String id,
        Integer sort,
        String resourceType,
        String resourceId,
        String resourceName,
        String status,
        String reportId,
        String errorMessage,
        LocalDateTime startTime,
        LocalDateTime endTime) {

    public static ExecTaskItemDTO of(ExecTaskItemPO item) {
        return new ExecTaskItemDTO(item.getId(), item.getSort(), item.getResourceType(), item.getResourceId(),
                item.getResourceName(), item.getStatus(), item.getReportId(), item.getErrorMessage(),
                item.getStartTime(), item.getEndTime());
    }
}
