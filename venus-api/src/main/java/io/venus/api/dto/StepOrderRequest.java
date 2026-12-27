package io.venus.api.dto;

import jakarta.validation.constraints.NotNull;

import java.util.List;

/** 调整步骤顺序：必须包含场景的全部步骤 ID，各一次。 */
public record StepOrderRequest(@NotNull List<String> stepIds) {
}
