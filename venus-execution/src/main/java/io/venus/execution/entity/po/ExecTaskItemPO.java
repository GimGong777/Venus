package io.venus.execution.entity.po;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import io.venus.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * t_exec_task_item：与报告 1:1（report_id 由应用保证唯一）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_exec_task_item")
public class ExecTaskItemPO extends BaseEntity {

    public static final String PENDING = "PENDING";
    public static final String RUNNING = "RUNNING";
    public static final String SUCCESS = "SUCCESS";
    public static final String FAILED = "FAILED";
    public static final String SKIPPED = "SKIPPED";

    /**
     * 任务
     */
    @TableField("task_id")
    private String taskId;

    /**
     * 执行顺序
     */
    @TableField("sort")
    private Integer sort;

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
     * 资源名快照。
     */
    @TableField("resource_name")
    private String resourceName;

    /**
     * 执行状态
     */
    @TableField("status")
    private String status;

    /**
     * 报告
     */
    @TableField("report_id")
    private String reportId;

    /**
     * 失败原因
     */
    @TableField("error_message")
    private String errorMessage;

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
}
