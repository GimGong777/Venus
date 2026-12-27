package io.venus.execution.entity.po;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import io.venus.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * t_exec_report：每个任务项一份报告。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_exec_report")
public class ExecReportPO extends BaseEntity {

    public static final String RUNNING = "RUNNING";
    public static final String SUCCESS = "SUCCESS";
    public static final String FAILED = "FAILED";

    /**
     * 任务
     */
    @TableField("task_id")
    private String taskId;

    /**
     * 任务项
     */
    @TableField("task_item_id")
    private String taskItemId;

    /**
     * 项目
     */
    @TableField("project_id")
    private String projectId;

    /**
     * API / SCENARIO / UI_CASE。
     */
    @TableField("resource_type")
    private String resourceType;

    /**
     * 资源标识
     */
    @TableField("resource_id")
    private String resourceId;

    /**
     * 报告名
     */
    @TableField("name")
    private String name;

    /**
     * 报告状态
     */
    @TableField("status")
    private String status;

    /**
     * 请求数（场景为 API 步骤数，UI 用例为 UI 步骤数）。
     */
    @TableField("request_count")
    private Integer requestCount;

    /**
     * 成功请求数
     */
    @TableField("success_count")
    private Integer successCount;

    /**
     * 失败请求数
     */
    @TableField("failed_count")
    private Integer failedCount;

    /**
     * 断言总数
     */
    @TableField("assertion_count")
    private Integer assertionCount;

    /**
     * 成功断言数
     */
    @TableField("assertion_success_count")
    private Integer assertionSuccessCount;

    /**
     * 总耗时毫秒数
     */
    @TableField("duration_ms")
    private Long durationMs;

    /**
     * 开始时间
     */
    @TableField("start_time")
    private LocalDateTime startTime;

    /**
     * 结束时间
     */
    @TableField("end_time")
    private LocalDateTime endTime;

    /**
     * 停止/失败说明。
     */
    @TableField("message")
    private String message;
}
