package io.venus.execution.dto;

import java.time.LocalDateTime;
import java.util.List;
import io.venus.execution.entity.po.ExecTaskPO;

/** 列表接口里 items 为空数组，详情接口带全部任务项。 */
public record ExecTaskDTO(
        String id,
        String projectId,
        String name,
        String status,
        Boolean stopRequested,
        Boolean stopOnFailure,
        String environmentId,
        Integer total,
        Integer success,
        Integer failed,
        String message,
        String createBy,
        String updateBy,
        LocalDateTime createTime,
        LocalDateTime startTime,
        LocalDateTime endTime,
        List<ExecTaskItemDTO> items) {

    public static ExecTaskDTO of(ExecTaskPO task, List<ExecTaskItemDTO> items) {
        return new ExecTaskDTO(task.getId(), task.getProjectId(), task.getName(), task.getStatus(),
                Boolean.TRUE.equals(task.getStopRequested()), Boolean.TRUE.equals(task.getStopOnFailure()),
                task.getEnvironmentId(), task.getTotal(), task.getSuccess(), task.getFailed(), task.getMessage(),
                task.getCreateBy(), task.getUpdateBy(), task.getCreateTime(), task.getStartTime(), task.getEndTime(), items);
    }
}
