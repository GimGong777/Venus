package io.venus.execution.dto;

import io.venus.ui.dto.UiStepDef;
import jakarta.validation.Valid;

import java.util.List;
import java.util.Map;

/**
 * 未保存的 UI 用例编辑内容。id 用于定位 e2e 工作区，使 AI 步骤的回放缓存可以复用：
 * 已保存的用例用其真实 id，新草稿由前端在创建时生成一次并在多次调试间复用。
 */
public record UiDebugCase(
        String id,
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
        List<@Valid UiStepDef> steps) {
}
