package io.venus.execution.dto;

import jakarta.validation.constraints.NotBlank;

/** type：API / SCENARIO / UI_CASE；id：资源 ID。MVP 允许同一资源重复选择。 */
public record ExecTaskItemRequest(@NotBlank(message = "资源类型不能为空") String type,
                                  @NotBlank(message = "资源 ID 不能为空") String id) {
}
