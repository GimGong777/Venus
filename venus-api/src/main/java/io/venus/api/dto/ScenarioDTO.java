package io.venus.api.dto;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import io.venus.api.entity.po.ScenarioPO;

/** 列表接口不带步骤（steps 为空数组），详情接口带全部步骤。 */
public record ScenarioDTO(String id, String projectId, String name, String description, String environmentId,
                          Map<String, String> variables, String failureStrategy, String createBy, String updateBy,
                          LocalDateTime createTime, LocalDateTime updateTime, List<ScenarioStepDTO> steps) {

    public static ScenarioDTO of(ScenarioPO s, List<ScenarioStepDTO> steps) {
        return new ScenarioDTO(s.getId(), s.getProjectId(), s.getName(), s.getDescription(),
                s.getEnvironmentId(), s.getVariables(), s.getFailureStrategy(), s.getCreateBy(), s.getUpdateBy(),
                s.getCreateTime(), s.getUpdateTime(), steps);
    }
}
