package io.venus.system.dto;

import io.venus.common.model.KeyValue;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import io.venus.system.entity.po.EnvironmentPO;

public record EnvironmentDTO(String id, String name, String baseUrl,
                             List<KeyValue> headers, Map<String, String> variables, Boolean enable,
                             String createBy, String updateBy,
                             LocalDateTime createTime, LocalDateTime updateTime) {

    public static EnvironmentDTO of(EnvironmentPO e) {
        return new EnvironmentDTO(e.getId(), e.getName(), e.getBaseUrl(),
                e.getHeaders(), e.getVariables(), Boolean.TRUE.equals(e.getEnable()),
                e.getCreateBy(), e.getUpdateBy(), e.getCreateTime(), e.getUpdateTime());
    }
}
