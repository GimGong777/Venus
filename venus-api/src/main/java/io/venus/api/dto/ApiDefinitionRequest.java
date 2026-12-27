package io.venus.api.dto;

import io.venus.api.dto.AssertionDef;
import io.venus.api.dto.ExtractorDef;
import io.venus.common.model.KeyValue;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

/** 创建与更新接口定义共用；枚举类字段大小写不敏感，timeoutMs/status/bodyType 为空取默认值。 */
public record ApiDefinitionRequest(
        @NotBlank
        @Size(max = 100)
        String name,
        @NotBlank
        String method,
        @NotBlank
        @Size(max = 500)
        String path,
        @Size(max = 50, message = "Header 最多 50 项")
        List<@Valid KeyValue> headers,
        @Size(max = 50, message = "Query 参数最多 50 项")
        List<@Valid KeyValue> queryParams,
        String bodyType,
        String body,
        @Size(max = 50, message = "断言最多 50 条")
        List<@Valid AssertionDef> assertions,
        @Size(max = 50, message = "提取器最多 50 条")
        List<@Valid ExtractorDef> extractors,
        Integer timeoutMs,
        String status,
        @Size(max = 1000)
        String description) {
}
