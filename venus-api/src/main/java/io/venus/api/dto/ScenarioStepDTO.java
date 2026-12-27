package io.venus.api.dto;

import java.time.LocalDateTime;
import java.util.Map;
import io.venus.api.entity.po.ScenarioStepPO;

public record ScenarioStepDTO(String id, String scenarioId, Integer sort, String name, String type,
                              String apiId, Integer delayMs, Map<String, String> variables, Boolean enable,
                              LocalDateTime createTime) {

    public static ScenarioStepDTO of(ScenarioStepPO s) {
        return new ScenarioStepDTO(s.getId(), s.getScenarioId(), s.getSort(), s.getName(), s.getType(),
                s.getApiId(), s.getDelayMs(), s.getVariables(), Boolean.TRUE.equals(s.getEnable()),
                s.getCreateTime());
    }
}
