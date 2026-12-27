package io.venus.api.entity.po;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import io.venus.api.dto.AssertionDef;
import io.venus.api.dto.ExtractorDef;
import io.venus.common.model.KeyValue;
import io.venus.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.List;
import java.util.Set;

/**
 * t_api_definition：MVP 把接口定义与接口用例合并为一个可执行实体。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName(value = "t_api_definition", autoResultMap = true)
public class ApiDefinitionPO extends BaseEntity {

    public static final Set<String> METHODS = Set.of("GET", "POST", "PUT", "DELETE", "PATCH", "HEAD", "OPTIONS");
    public static final Set<String> BODY_TYPES = Set.of("NONE", "JSON", "FORM", "RAW");
    public static final Set<String> STATUSES = Set.of("DRAFT", "READY");
    public static final int DEFAULT_TIMEOUT_MS = 30000;

    /**
     * 项目
     */
    @TableField("project_id")
    private String projectId;

    /**
     * 接口名
     */
    @TableField("name")
    private String name;

    /**
     * 请求方法
     */
    @TableField("method")
    private String method;

    /**
     * 相对路径或完整 URL。
     */
    @TableField("path")
    private String path;

    /**
     * 请求头
     */
    @TableField(value = "headers", typeHandler = JacksonTypeHandler.class)
    private List<KeyValue> headers;

    /**
     * 查询参数
     */
    @TableField(value = "query_params", typeHandler = JacksonTypeHandler.class)
    private List<KeyValue> queryParams;

    /**
     * NONE / JSON / FORM / RAW。
     */
    @TableField("body_type")
    private String bodyType;

    /**
     * 请求体
     */
    @TableField("body")
    private String body;

    /**
     * 断言规则
     */
    @TableField(value = "assertions", typeHandler = JacksonTypeHandler.class)
    private List<AssertionDef> assertions;

    /**
     * 提取规则
     */
    @TableField(value = "extractors", typeHandler = JacksonTypeHandler.class)
    private List<ExtractorDef> extractors;

    /**
     * 超时毫秒数
     */
    @TableField("timeout_ms")
    private Integer timeoutMs;

    /**
     * DRAFT / READY。
     */
    @TableField("status")
    private String status;

    /**
     * 接口描述
     */
    @TableField("description")
    private String description;
}
