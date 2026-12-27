package io.venus.ui.entity.po;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import io.venus.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.Map;

/**
 * t_ui_case：name 即 e2e 用例标题，修改会使 AI 步骤的回放缓存失效。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName(value = "t_ui_case", autoResultMap = true)
public class UiCasePO extends BaseEntity {

    public static final String STOP = "STOP";
    public static final String CONTINUE = "CONTINUE";

    /**
     * 项目
     */
    @TableField("project_id")
    private String projectId;

    /**
     * 用例名
     */
    @TableField("name")
    private String name;

    /**
     * 用例描述
     */
    @TableField("description")
    private String description;

    /**
     * 页面默认环境；执行时以任务指定的环境为准。
     */
    @TableField("environment_id")
    private String environmentId;

    /**
     * MVP 固定 chromium。
     */
    @TableField("browser")
    private String browser;

    /**
     * 是否无头
     */
    @TableField("headless")
    private Boolean headless;

    /**
     * 单步骤默认超时。
     */
    @TableField("timeout_ms")
    private Integer timeoutMs;

    /**
     * 单用例总超时。
     */
    @TableField("case_timeout_ms")
    private Integer caseTimeoutMs;

    /**
     * 用例变量
     */
    @TableField(value = "variables", typeHandler = JacksonTypeHandler.class)
    private Map<String, String> variables;

    /**
     * STOP / CONTINUE。
     */
    @TableField("failure_strategy")
    private String failureStrategy;

    /**
     * AI 步骤的屏面说明，追加到 e2e 的 agentContext。
     */
    @TableField("agent_context")
    private String agentContext;
}
