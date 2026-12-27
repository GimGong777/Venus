package io.venus.ui.dto;

import jakarta.validation.constraints.NotNull;

import java.util.List;

/** 调整 UI 用例步骤顺序：必须包含用例的全部步骤 ID，各一次。 */
public record StepOrderRequest(@NotNull List<String> stepIds) {
}
