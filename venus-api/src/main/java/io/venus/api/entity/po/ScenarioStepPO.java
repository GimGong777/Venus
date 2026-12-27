package io.venus.api.entity.po;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import io.venus.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.Map;

/**
 * 场景步骤，sort 从 1 连续编号，由服务端维护。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName(value = "t_api_scenario_step", autoResultMap = true)
public class ScenarioStepPO extends BaseEntity {

    public static final String TYPE_API = "API";
    public static final String TYPE_DELAY = "DELAY";

    /**
     * 场景
     */
    @TableField("scenario_id")
    private String scenarioId;

    /**
     * 步骤顺序
     */
    @TableField("sort")
    private Integer sort;

    /**
     * 步骤名
     */
    @TableField("name")
    private String name;

    /**
     * API / DELAY。
     */
    @TableField("type")
    private String type;

    /**
     * API 步骤引用的接口定义。
     */
    @TableField(value = "api_id", updateStrategy = FieldStrategy.ALWAYS)
    private String apiId;

    /**
     * 延时毫秒（DELAY）。
     */
    @TableField(value = "delay_ms", updateStrategy = FieldStrategy.ALWAYS)
    private Integer delayMs;

    /**
     * 步骤级变量覆盖。
     */
    @TableField(value = "variables", typeHandler = JacksonTypeHandler.class)
    private Map<String, String> variables;

    /**
     * 是否启用
     */
    @TableField("enable")
    private Boolean enable;
}
