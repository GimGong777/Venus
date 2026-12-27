package io.venus.ui.dto;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import io.venus.ui.entity.po.UiCasePO;

/** 列表接口里 steps 为空数组，详情接口带全部步骤。 */
public record UiCaseDTO(
        String id,
        String projectId,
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
        String createBy,
        String updateBy,
        LocalDateTime createTime,
        LocalDateTime updateTime,
        List<UiStepDTO> steps) {

    public static UiCaseDTO of(UiCasePO c, List<UiStepDTO> steps) {
        return new UiCaseDTO(c.getId(), c.getProjectId(), c.getName(), c.getDescription(), c.getEnvironmentId(),
                c.getBrowser(), Boolean.TRUE.equals(c.getHeadless()), c.getTimeoutMs(), c.getCaseTimeoutMs(),
                c.getFailureStrategy(), c.getAgentContext(), c.getVariables(), c.getCreateBy(), c.getUpdateBy(),
                c.getCreateTime(), c.getUpdateTime(), steps);
    }
}
