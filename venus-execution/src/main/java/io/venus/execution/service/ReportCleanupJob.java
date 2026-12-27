package io.venus.execution.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import io.venus.common.util.TimeUtils;
import io.venus.execution.config.ExecutionProperties;
import io.venus.execution.entity.po.ExecReportPO;
import io.venus.execution.mapper.ExecReportMapper;
import io.venus.execution.entity.po.ExecReportStepPO;
import io.venus.execution.mapper.ExecReportStepMapper;
import io.venus.ui.service.ScreenshotService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;
import io.venus.execution.entity.po.ExecTaskPO;
import io.venus.execution.entity.po.ExecTaskItemPO;
import io.venus.execution.mapper.ExecTaskItemMapper;
import io.venus.execution.mapper.ExecTaskMapper;

/**
 * 每日 03:00 清理超过保留期的报告、任务与截图（详细设计 5.6）。
 * 先删截图文件再删数据库记录；分批执行，避免长事务。
 */
@Slf4j
@Component
public class ReportCleanupJob {

    private static final int BATCH = 1000;
    /** 批次数上限，防止删除异常时无限循环。 */
    private static final int MAX_BATCHES = 1000;

    private final ExecReportMapper execReportMapper;
    private final ExecReportStepMapper execReportStepMapper;
    private final ExecTaskMapper execTaskMapper;
    private final ExecTaskItemMapper execTaskItemMapper;
    private final ScreenshotService screenshotService;
    private final ExecutionProperties properties;

    public ReportCleanupJob(ExecReportMapper execReportMapper, ExecReportStepMapper execReportStepMapper,
                            ExecTaskMapper execTaskMapper, ExecTaskItemMapper execTaskItemMapper,
                            ScreenshotService screenshotService, ExecutionProperties properties) {
        this.execReportMapper = execReportMapper;
        this.execReportStepMapper = execReportStepMapper;
        this.execTaskMapper = execTaskMapper;
        this.execTaskItemMapper = execTaskItemMapper;
        this.screenshotService = screenshotService;
        this.properties = properties;
    }

    @Scheduled(cron = "0 0 3 * * ?")
    public void clean() {
        LocalDateTime cutoff = TimeUtils.now().minusDays(properties.getRetentionDays());
        int reports = cleanReports(cutoff);
        int tasks = cleanTasks(cutoff);
        log.info("清理完成：报告 {} 份、任务 {} 个（保留 {} 天）", reports, tasks, properties.getRetentionDays());
    }

    private int cleanReports(LocalDateTime cutoff) {
        int total = 0;
        for (int i = 0; i < MAX_BATCHES; i++) {
            List<String> reportIds = ids(execReportMapper.selectObjs(Wrappers.<ExecReportPO>lambdaQuery()
                    .select(ExecReportPO::getId)
                    .lt(ExecReportPO::getCreateTime, cutoff)
                    .orderByAsc(ExecReportPO::getCreateTime)
                    .last("LIMIT " + BATCH)));
            if (reportIds.isEmpty()) {
                return total;
            }
            for (Object path : execReportStepMapper.selectObjs(Wrappers.<ExecReportStepPO>lambdaQuery()
                    .select(ExecReportStepPO::getScreenshotPath)
                    .in(ExecReportStepPO::getReportId, reportIds)
                    .isNotNull(ExecReportStepPO::getScreenshotPath))) {
                try {
                    screenshotService.delete(String.valueOf(path));
                } catch (Exception e) {
                    // 文件缺失或不可读不阻断清理
                    log.debug("截图删除失败: {}", path);
                }
            }
            execReportStepMapper.delete(Wrappers.<ExecReportStepPO>lambdaQuery()
                    .in(ExecReportStepPO::getReportId, reportIds));
            execReportMapper.delete(Wrappers.<ExecReportPO>lambdaQuery().in(ExecReportPO::getId, reportIds));
            total += reportIds.size();
            if (reportIds.size() < BATCH) {
                return total;
            }
        }
        return total;
    }

    private int cleanTasks(LocalDateTime cutoff) {
        int total = 0;
        for (int i = 0; i < MAX_BATCHES; i++) {
            List<String> taskIds = ids(execTaskMapper.selectObjs(Wrappers.<ExecTaskPO>lambdaQuery()
                    .select(ExecTaskPO::getId)
                    .lt(ExecTaskPO::getCreateTime, cutoff)
                    .orderByAsc(ExecTaskPO::getCreateTime)
                    .last("LIMIT " + BATCH)));
            if (taskIds.isEmpty()) {
                return total;
            }
            execTaskItemMapper.delete(Wrappers.<ExecTaskItemPO>lambdaQuery()
                    .in(ExecTaskItemPO::getTaskId, taskIds));
            execTaskMapper.delete(Wrappers.<ExecTaskPO>lambdaQuery().in(ExecTaskPO::getId, taskIds));
            total += taskIds.size();
            if (taskIds.size() < BATCH) {
                return total;
            }
        }
        return total;
    }

    private static List<String> ids(List<Object> objects) {
        return objects.stream().filter(o -> o != null).map(String::valueOf).toList();
    }
}
