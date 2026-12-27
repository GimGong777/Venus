package io.venus.execution.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import io.venus.common.util.TimeUtils;
import io.venus.execution.entity.po.ExecReportPO;
import io.venus.execution.mapper.ExecReportMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;
import io.venus.execution.entity.po.ExecTaskPO;
import io.venus.execution.entity.po.ExecTaskItemPO;
import io.venus.execution.mapper.ExecTaskItemMapper;
import io.venus.execution.mapper.ExecTaskMapper;

/**
 * 启动时修复上次运行遗留的中断状态（详细设计 8.12）：
 * RUNNING 的任务/报告置 FAILED，未执行的任务项置 SKIPPED；PENDING 任务保留，由调度器继续执行。
 */
@Slf4j
@Component
public class TaskRecoveryRunner implements ApplicationRunner {

    static final String INTERRUPTED = "服务重启导致任务中断";

    private final ExecTaskMapper execTaskMapper;
    private final ExecTaskItemMapper execTaskItemMapper;
    private final ExecReportMapper execReportMapper;

    public TaskRecoveryRunner(ExecTaskMapper execTaskMapper, ExecTaskItemMapper execTaskItemMapper,
                              ExecReportMapper execReportMapper) {
        this.execTaskMapper = execTaskMapper;
        this.execTaskItemMapper = execTaskItemMapper;
        this.execReportMapper = execReportMapper;
    }

    @Override
    public void run(ApplicationArguments args) {
        LocalDateTime now = TimeUtils.now();
        List<Object> running = execTaskMapper.selectObjs(Wrappers.<ExecTaskPO>lambdaQuery()
                .select(ExecTaskPO::getId).eq(ExecTaskPO::getStatus, ExecTaskPO.RUNNING));
        if (!running.isEmpty()) {
            List<String> taskIds = running.stream().map(String::valueOf).toList();
            execTaskItemMapper.update(null, Wrappers.<ExecTaskItemPO>lambdaUpdate()
                    .in(ExecTaskItemPO::getTaskId, taskIds)
                    .eq(ExecTaskItemPO::getStatus, ExecTaskItemPO.RUNNING)
                    .set(ExecTaskItemPO::getStatus, ExecTaskItemPO.FAILED)
                    .set(ExecTaskItemPO::getErrorMessage, "服务重启导致执行中断")
                    .set(ExecTaskItemPO::getUpdateBy, "system")
                    .set(ExecTaskItemPO::getUpdateTime, now)
                    .set(ExecTaskItemPO::getEndTime, now));
            // 中断任务里还没轮到的任务项不会再执行，直接标记为跳过
            execTaskItemMapper.update(null, Wrappers.<ExecTaskItemPO>lambdaUpdate()
                    .in(ExecTaskItemPO::getTaskId, taskIds)
                    .eq(ExecTaskItemPO::getStatus, ExecTaskItemPO.PENDING)
                    .set(ExecTaskItemPO::getStatus, ExecTaskItemPO.SKIPPED)
                    .set(ExecTaskItemPO::getErrorMessage, INTERRUPTED)
                    .set(ExecTaskItemPO::getUpdateBy, "system")
                    .set(ExecTaskItemPO::getUpdateTime, now));
            execTaskMapper.update(null, Wrappers.<ExecTaskPO>lambdaUpdate()
                    .in(ExecTaskPO::getId, taskIds)
                    .set(ExecTaskPO::getStatus, ExecTaskPO.FAILED)
                    .set(ExecTaskPO::getMessage, INTERRUPTED)
                    .set(ExecTaskPO::getUpdateBy, "system")
                    .set(ExecTaskPO::getUpdateTime, now)
                    .set(ExecTaskPO::getEndTime, now));
            log.warn("已将 {} 个因服务重启而中断的任务标记为 FAILED", taskIds.size());
        }
        execReportMapper.update(null, Wrappers.<ExecReportPO>lambdaUpdate()
                .eq(ExecReportPO::getStatus, ExecReportPO.RUNNING)
                .set(ExecReportPO::getStatus, ExecReportPO.FAILED)
                .set(ExecReportPO::getMessage, INTERRUPTED)
                .set(ExecReportPO::getUpdateBy, "system")
                .set(ExecReportPO::getUpdateTime, now)
                .set(ExecReportPO::getEndTime, now));
    }
}
