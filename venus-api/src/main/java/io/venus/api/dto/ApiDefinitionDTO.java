package io.venus.api.dto;

import io.venus.api.dto.AssertionDef;
import io.venus.api.dto.ExtractorDef;
import io.venus.common.model.KeyValue;

import java.time.LocalDateTime;
import java.util.List;
import io.venus.api.entity.po.ApiDefinitionPO;

public record ApiDefinitionDTO(String id, String projectId, String name, String method, String path,
                               List<KeyValue> headers, List<KeyValue> queryParams, String bodyType, String body,
                               List<AssertionDef> assertions, List<ExtractorDef> extractors,
                               Integer timeoutMs, String status, String description,
                               String createBy, String updateBy,
                               LocalDateTime createTime, LocalDateTime updateTime) {

    public static ApiDefinitionDTO of(ApiDefinitionPO d) {
        return new ApiDefinitionDTO(d.getId(), d.getProjectId(), d.getName(), d.getMethod(), d.getPath(),
                d.getHeaders(), d.getQueryParams(), d.getBodyType(), d.getBody(),
                d.getAssertions(), d.getExtractors(), d.getTimeoutMs(), d.getStatus(), d.getDescription(),
                d.getCreateBy(), d.getUpdateBy(), d.getCreateTime(), d.getUpdateTime());
    }
}
