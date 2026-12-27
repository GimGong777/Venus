package io.venus.execution.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import io.venus.auth.security.CurrentUser;
import io.venus.common.error.BizException;
import io.venus.common.util.TimeUtils;
import io.venus.execution.entity.po.ExecReportPO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.function.BooleanSupplier;
import io.venus.execution.entity.po.ExecTaskPO;
import io.venus.execution.entity.po.ExecTaskItemPO;
import io.venus.execution.mapper.ExecTaskItemMapper;
import io.venus.execution.mapper.ExecTaskMapper;

/** 在 exec-task 线程里执行一个已领取的任务（详细设计 8.3）。 */
@Slf4j
@Component
public class TaskRunner {

    private static final int ERROR_MAX = 2000;

    private final ExecTaskMapper execTaskMapper;
    private final ExecTaskItemMapper execTaskItemMapper;
    private final ExecTaskService execTaskService;
    private final ItemExecutionService itemExecutionService;

    public TaskRunner(ExecTaskMapper execTaskMapper, ExecTaskItemMapper execTaskItemMapper,
                      ExecTaskService execTaskService, ItemExecutionService itemExecutionService) {
        this.execTaskMapper = execTaskMapper;
        this.execTaskItemMapper = execTaskItemMapper;
        this.execTaskService = execTaskService;
        this.itemExecutionService = itemExecutionService;
    }

    public void run(String taskId) {
        ExecTaskPO task = execTaskMapper.selectById(taskId);
        if (task == null) {
            return;
        }
        List<ExecTaskItemPO> items = execTaskService.listItems(taskId);
        BooleanSupplier stopRequested = () -> execTaskService.isStopRequested(taskId);
        int success = 0;
        int failed = 0;
        boolean stopped = false;
        log.info("[task={}] 开始执行，共 {} 个任务项", taskId, items.size());

        for (ExecTaskItemPO item : items) {
            // 停止检查点 1：任务项开始前
            if (stopRequested.getAsBoolean()) {
                skip(item, "任务已停止");
                stopped = true;
                continue;
            }
            if (Boolean.TRUE.equals(task.getStopOnFailure()) && failed > 0) {
                skip(item, "前序失败，任务停止");
                continue;
            }
            try {
                markRunning(item);
                ExecReportPO report = itemExecutionService.execute(task, item, stopRequested);
                if (ExecReportPO.SUCCESS.equals(report.getStatus())) {
                    success++;
                    finishItem(item, ExecTaskItemPO.SUCCESS, null);
                } else {
                    failed++;
                    finishItem(item, ExecTaskItemPO.FAILED, report.getMessage());
                }
            } catch (Exception e) {
                failed++;
                log.warn("[task={}] [item={}] 执行失败: {}", taskId, item.getId(), e.toString());
                finishItem(item, ExecTaskItemPO.FAILED, message(e));
            }
        }

        // 覆盖“最后一项执行期间收到停止”的情况
        stopped = stopped || stopRequested.getAsBoolean();
        String status = stopped ? ExecTaskPO.STOPPED : (failed > 0 ? ExecTaskPO.FAILED : ExecTaskPO.SUCCESS);
        execTaskMapper.update(null, Wrappers.<ExecTaskPO>lambdaUpdate()
                .eq(ExecTaskPO::getId, taskId)
                .set(ExecTaskPO::getStatus, status)
                .set(ExecTaskPO::getSuccess, success)
                .set(ExecTaskPO::getFailed, failed)
                .set(stopped, ExecTaskPO::getMessage, "任务已停止")
                .set(ExecTaskPO::getUpdateBy, CurrentUser.idOrSystem())
                .set(ExecTaskPO::getUpdateTime, TimeUtils.now())
                .set(ExecTaskPO::getEndTime, TimeUtils.now()));
        log.info("[task={}] 执行结束：status={} success={} failed={}", taskId, status, success, failed);
    }

    private void markRunning(ExecTaskItemPO item) {
        execTaskItemMapper.update(null, Wrappers.<ExecTaskItemPO>lambdaUpdate()
                .eq(ExecTaskItemPO::getId, item.getId())
                .set(ExecTaskItemPO::getStatus, ExecTaskItemPO.RUNNING)
                .set(ExecTaskItemPO::getUpdateBy, CurrentUser.idOrSystem())
                .set(ExecTaskItemPO::getUpdateTime, TimeUtils.now())
                .set(ExecTaskItemPO::getStartTime, TimeUtils.now()));
    }

    private void finishItem(ExecTaskItemPO item, String status, String errorMessage) {
        execTaskItemMapper.update(null, Wrappers.<ExecTaskItemPO>lambdaUpdate()
                .eq(ExecTaskItemPO::getId, item.getId())
                .set(ExecTaskItemPO::getStatus, status)
                .set(errorMessage != null, ExecTaskItemPO::getErrorMessage, errorMessage)
                .set(ExecTaskItemPO::getUpdateBy, CurrentUser.idOrSystem())
                .set(ExecTaskItemPO::getUpdateTime, TimeUtils.now())
                .set(ExecTaskItemPO::getEndTime, TimeUtils.now()));
    }

    private void skip(ExecTaskItemPO item, String reason) {
        execTaskItemMapper.update(null, Wrappers.<ExecTaskItemPO>lambdaUpdate()
                .eq(ExecTaskItemPO::getId, item.getId())
                .set(ExecTaskItemPO::getStatus, ExecTaskItemPO.SKIPPED)
                .set(ExecTaskItemPO::getErrorMessage, reason)
                .set(ExecTaskItemPO::getUpdateBy, CurrentUser.idOrSystem())
                .set(ExecTaskItemPO::getUpdateTime, TimeUtils.now()));
    }

    private static String message(Throwable e) {
        if (e instanceof BizException) {
            return e.getMessage();
        }
        String message = e.getMessage() == null || e.getMessage().isBlank() ? e.getClass().getSimpleName() : e.getMessage();
        return ReportService.abbreviate(message, ERROR_MAX);
    }
}
