package io.venus.ui.dto;

import io.venus.ui.dto.UiStepDef;

import java.util.List;
import java.util.Map;

/**
 * UI 用例的创建/更新入参。steps 非 null 时整体保存（先删后插，sort 按数组顺序从 1 编号）；
 * 更新时 steps 为 null 表示不改步骤。
 */
public record UiCaseRequest(
        String name,
        String description,
        String environmentId,
        String browser,
        Boolean headless,
        Integer timeoutMs,
        Integer caseTimeoutMs,
        String failureStrategy,
        String agentContext,
        Map<String, String> variables,
        List<UiStepDef> steps) {
}
