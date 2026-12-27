package io.venus.execution.entity.po;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import io.venus.system.entity.po.EnvironmentPO;
import io.venus.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * t_exec_task：任务执行与统计；历史数据按保留天数定时清理。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName(value = "t_exec_task", autoResultMap = true)
public class ExecTaskPO extends BaseEntity {

    public static final String PENDING = "PENDING";
    public static final String RUNNING = "RUNNING";
    public static final String SUCCESS = "SUCCESS";
    public static final String FAILED = "FAILED";
    public static final String STOPPED = "STOPPED";

    /**
     * 项目
     */
    @TableField("project_id")
    private String projectId;

    /**
     * 执行环境
     */
    @TableField("environment_id")
    private String environmentId;

    /**
     * 创建任务时的环境快照（baseUrl/headers/variables），保证执行可复现。
     */
    @TableField(value = "environment_snapshot", typeHandler = JacksonTypeHandler.class)
    private EnvironmentPO environmentSnapshot;

    /**
     * 任务名
     */
    @TableField("name")
    private String name;

    /**
     * 任务状态
     */
    @TableField("status")
    private String status;

    /**
     * 停止标记
     */
    @TableField("stop_requested")
    private Boolean stopRequested;

    /**
     * 失败即停
     */
    @TableField("stop_on_failure")
    private Boolean stopOnFailure;

    /**
     * 任务项总数
     */
    @TableField("total")
    private Integer total;

    /**
     * 成功项数
     */
    @TableField("success")
    private Integer success;

    /**
     * 失败项数
     */
    @TableField("failed")
    private Integer failed;

    /**
     * 任务级说明，如“服务重启导致任务中断”。
     */
    @TableField("message")
    private String message;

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
