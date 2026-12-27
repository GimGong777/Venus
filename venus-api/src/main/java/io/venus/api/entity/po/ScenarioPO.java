package io.venus.api.entity.po;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import io.venus.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.Map;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName(value = "t_api_scenario", autoResultMap = true)
public class ScenarioPO extends BaseEntity {

    public static final String STOP = "STOP";
    public static final String CONTINUE = "CONTINUE";

    /**
     * 项目
     */
    @TableField("project_id")
    private String projectId;

    /**
     * 场景名
     */
    @TableField("name")
    private String name;

    /**
     * 场景描述
     */
    @TableField("description")
    private String description;

    /**
     * 页面默认环境；执行时以任务指定的环境为准。
     */
    @TableField("environment_id")
    private String environmentId;

    /**
     * 场景变量
     */
    @TableField(value = "variables", typeHandler = JacksonTypeHandler.class)
    private Map<String, String> variables;

    /**
     * STOP / CONTINUE。
     */
    @TableField("failure_strategy")
    private String failureStrategy;
}
