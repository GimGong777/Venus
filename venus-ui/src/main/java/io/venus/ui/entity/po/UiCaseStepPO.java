package io.venus.ui.entity.po;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import io.venus.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * t_ui_case_step：sort 从 1 连续编号，由服务端维护。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_ui_case_step")
public class UiCaseStepPO extends BaseEntity {

    /**
     * 用例
     */
    @TableField("case_id")
    private String caseId;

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
     * 取值见 UiAction。
     */
    @TableField("action")
    private String action;

    /**
     * CSS / XPATH / TEXT / TEST_ID。
     */
    @TableField(value = "locator_type", updateStrategy = FieldStrategy.ALWAYS)
    private String locatorType;

    /**
     * 定位值
     */
    @TableField(value = "locator_value", updateStrategy = FieldStrategy.ALWAYS)
    private String locatorValue;

    /**
     * 输入值 / 断言期望值 / URL / AI 指令。
     */
    @TableField(value = "input_value", updateStrategy = FieldStrategy.ALWAYS)
    private String inputValue;

    /**
     * 步骤超时，空取用例默认。
     */
    @TableField(value = "timeout_ms", updateStrategy = FieldStrategy.ALWAYS)
    private Integer timeoutMs;

    /**
     * 成功后是否截图。
     */
    @TableField("screenshot")
    private Boolean screenshot;

    /**
     * 是否启用
     */
    @TableField("enable")
    private Boolean enable;
}
