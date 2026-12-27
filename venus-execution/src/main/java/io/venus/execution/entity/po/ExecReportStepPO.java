package io.venus.execution.entity.po;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import io.venus.execution.dto.AssertionResult;
import io.venus.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.List;

/**
 * t_exec_report_step：API 步骤与 UI 步骤共用一张表，按 step_type 区分。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName(value = "t_exec_report_step", autoResultMap = true)
public class ExecReportStepPO extends BaseEntity {

    public static final String TYPE_API = "API";
    public static final String TYPE_UI = "UI";

    /**
     * 报告
     */
    @TableField("report_id")
    private String reportId;

    /**
     * API / UI。
     */
    @TableField("step_type")
    private String stepType;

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
     * HTTP 方法（API 步骤）。
     */
    @TableField("method")
    private String method;

    /**
     * 请求 URL / 页面 URL。
     */
    @TableField("url")
    private String url;

    /**
     * 请求头 JSON。
     */
    @TableField("request_headers")
    private String requestHeaders;

    /**
     * 请求体
     */
    @TableField("request_body")
    private String requestBody;

    /**
     * 响应状态码
     */
    @TableField("response_status")
    private Integer responseStatus;

    /**
     * 响应头 JSON。
     */
    @TableField("response_headers")
    private String responseHeaders;

    /**
     * 响应体（截断 64KB）。
     */
    @TableField("response_body")
    private String responseBody;

    /**
     * UI 操作（NAVIGATE/CLICK/FILL/...）。
     */
    @TableField("action")
    private String action;

    /**
     * UI 定位器（类型 + 值）。
     */
    @TableField("selector")
    private String selector;

    /**
     * 页面地址
     */
    @TableField("page_url")
    private String pageUrl;

    /**
     * 截图相对路径。
     */
    @TableField("screenshot_path")
    private String screenshotPath;

    /**
     * UI 步骤日志（含 e2e 错误码与 AI 步骤的回放决策）。
     */
    @TableField("log")
    private String log;

    /**
     * 耗时毫秒数
     */
    @TableField("duration_ms")
    private Long durationMs;

    /**
     * SUCCESS / FAILED。
     */
    @TableField("status")
    private String status;

    /**
     * 断言结果
     */
    @TableField(value = "assertion_result", typeHandler = JacksonTypeHandler.class)
    private List<AssertionResult> assertionResult;

    /**
     * 错误信息
     */
    @TableField("error_message")
    private String errorMessage;
}
