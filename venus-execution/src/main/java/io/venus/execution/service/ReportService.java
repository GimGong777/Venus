package io.venus.execution.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import io.venus.api.entity.po.ScenarioStepPO;
import io.venus.auth.security.CurrentUser;
import io.venus.common.api.PageQuery;
import io.venus.common.api.PageResult;
import io.venus.common.error.BizException;
import io.venus.common.error.ErrorCode;
import io.venus.common.util.IdUtils;
import io.venus.common.util.JsonUtils;
import io.venus.common.util.TimeUtils;
import io.venus.execution.config.ExecutionProperties;
import io.venus.execution.dto.StepResult;
import io.venus.execution.dto.AssertionResult;
import io.venus.execution.entity.po.ExecTaskPO;
import io.venus.execution.entity.po.ExecTaskItemPO;
import io.venus.execution.mapper.ExecTaskItemMapper;
import io.venus.execution.mapper.ExecTaskMapper;
import io.venus.auth.service.ProjectAccessService;
import io.venus.system.db.Pages;
import io.venus.ui.entity.po.UiCaseStepPO;
import io.venus.ui.enums.UiAction;
import io.venus.ui.dto.UiCaseResult;
import io.venus.ui.dto.UiStepResult;
import io.venus.ui.service.ScreenshotService;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import io.venus.execution.dto.ReportDTO;
import io.venus.execution.dto.ReportStepDTO;
import io.venus.execution.dto.TaskReportDTO;
import io.venus.execution.entity.po.ExecReportPO;
import io.venus.execution.entity.po.ExecReportStepPO;
import io.venus.execution.mapper.ExecReportMapper;
import io.venus.execution.mapper.ExecReportStepMapper;

/** 报告的创建、步骤写入、汇总与查询（详细设计 8.11）。 */
@Service
public class ReportService {

    /** 入库截断后的正文以这段结尾。 */
    public static final String TRUNCATED_MARK = "\n...[truncated]";
    private static final int MESSAGE_MAX = 1000;
    private static final int ERROR_MAX = 2000;

    private final ExecReportMapper execReportMapper;
    private final ExecReportStepMapper execReportStepMapper;
    private final ExecTaskMapper execTaskMapper;
    private final ExecTaskItemMapper execTaskItemMapper;
    private final ProjectAccessService access;
    private final ScreenshotService screenshotService;
    private final ExecutionProperties properties;

    public ReportService(ExecReportMapper execReportMapper, ExecReportStepMapper execReportStepMapper,
                         ExecTaskMapper execTaskMapper, ExecTaskItemMapper execTaskItemMapper,
                         ProjectAccessService access, ScreenshotService screenshotService,
                         ExecutionProperties properties) {
        this.execReportMapper = execReportMapper;
        this.execReportStepMapper = execReportStepMapper;
        this.execTaskMapper = execTaskMapper;
        this.execTaskItemMapper = execTaskItemMapper;
        this.access = access;
        this.screenshotService = screenshotService;
        this.properties = properties;
    }

    /** 插入 RUNNING 报告，并把 report_id 回写到任务项。 */
    public ExecReportPO create(ExecTaskPO task, ExecTaskItemPO item) {
        LocalDateTime now = TimeUtils.now();
        String operator = CurrentUser.idOrSystem();
        ExecReportPO report = new ExecReportPO();
        report.setId(IdUtils.uuid());
        report.setTaskId(task.getId());
        report.setTaskItemId(item.getId());
        report.setProjectId(task.getProjectId());
        report.setResourceType(item.getResourceType());
        report.setResourceId(item.getResourceId());
        report.setName(item.getResourceName());
        report.setStatus(ExecReportPO.RUNNING);
        report.setRequestCount(0);
        report.setSuccessCount(0);
        report.setFailedCount(0);
        report.setAssertionCount(0);
        report.setAssertionSuccessCount(0);
        report.setDurationMs(0L);
        report.setStartTime(now);
        report.setCreateBy(operator);
        report.setUpdateBy(operator);
        report.setCreateTime(now);
        report.setUpdateTime(now);
        execReportMapper.insert(report);
        execTaskItemMapper.update(null, Wrappers.<ExecTaskItemPO>lambdaUpdate()
                .eq(ExecTaskItemPO::getId, item.getId())
                .set(ExecTaskItemPO::getReportId, report.getId())
                .set(ExecTaskItemPO::getUpdateBy, operator)
                .set(ExecTaskItemPO::getUpdateTime, now));
        return report;
    }

    /** 接口项：写 1 条步骤 + 汇总。 */
    public void saveSingle(ExecReportPO report, StepResult result) {
        execReportStepMapper.insert(apiStep(report, 1, report.getName(), result));
        report.setRequestCount(1);
        report.setSuccessCount(result.success() ? 1 : 0);
        report.setFailedCount(result.success() ? 0 : 1);
        report.setAssertionCount(result.assertions().size());
        report.setAssertionSuccessCount((int) result.assertions().stream().filter(AssertionResult::passed).count());
        execReportMapper.updateById(touch(report));
    }

    /** 场景项：写一条步骤；汇总在场景结束时由 updateScenarioSummary 写入。 */
    public void saveScenarioStep(ExecReportPO report, ScenarioStepPO scenarioStep, StepResult result) {
        execReportStepMapper.insert(apiStep(report, scenarioStep.getSort(), scenarioStep.getName(), result));
    }

    public void updateScenarioSummary(ExecReportPO report, int requestCount, int success, int failed,
                                      int assertionCount, int assertionSuccess) {
        report.setRequestCount(requestCount);
        report.setSuccessCount(success);
        report.setFailedCount(failed);
        report.setAssertionCount(assertionCount);
        report.setAssertionSuccessCount(assertionSuccess);
        execReportMapper.updateById(touch(report));
    }

    /** UI 项：写 UI 步骤（含截图路径与日志）+ 汇总；UI 的 ASSERT_* 步骤计入断言统计。 */
    public void saveUiSteps(ExecReportPO report, UiCaseResult result, List<UiCaseStepPO> caseSteps) {
        Map<Integer, UiCaseStepPO> bySort = new HashMap<>();
        for (UiCaseStepPO step : caseSteps == null ? List.<UiCaseStepPO>of() : caseSteps) {
            bySort.put(step.getSort(), step);
        }
        int success = 0;
        int failed = 0;
        int assertionCount = 0;
        int assertionSuccess = 0;
        LocalDateTime now = TimeUtils.now();
        String operator = CurrentUser.idOrSystem();
        for (UiStepResult r : result.steps() == null ? List.<UiStepResult>of() : result.steps()) {
            ExecReportStepPO step = new ExecReportStepPO();
            step.setId(IdUtils.uuid());
            step.setReportId(report.getId());
            step.setStepType(ExecReportStepPO.TYPE_UI);
            step.setSort(r.sort());
            step.setName(r.name());
            step.setAction(r.action());
            step.setSelector(r.selector());
            step.setPageUrl(r.pageUrl());
            step.setScreenshotPath(r.screenshotPath());
            step.setLog(r.log());
            step.setDurationMs(r.durationMs());
            step.setStatus(r.success() ? StepResult.SUCCESS : StepResult.FAILED);
            boolean isAssert = UiAction.parse(r.action()).map(UiAction::isAssert).orElse(false);
            if (isAssert) {
                UiCaseStepPO source = bySort.get(r.sort());
                assertionCount++;
                if (r.success()) {
                    assertionSuccess++;
                }
                String actual = "ASSERT_URL".equalsIgnoreCase(r.action()) ? r.pageUrl() : null;
                step.setAssertionResult(List.of(new AssertionResult(r.action(), null,
                        source == null ? null : source.getInputValue(), actual, r.success(), r.errorMessage())));
            } else {
                step.setAssertionResult(List.of());
            }
            step.setErrorMessage(r.errorMessage() == null ? null : abbreviate(r.errorMessage(), ERROR_MAX));
            step.setCreateBy(operator);
            step.setUpdateBy(operator);
            step.setCreateTime(now);
            step.setUpdateTime(now);
            execReportStepMapper.insert(step);
            if (r.success()) {
                success++;
            } else {
                failed++;
            }
        }
        report.setRequestCount(success + failed);
        report.setSuccessCount(success);
        report.setFailedCount(failed);
        report.setAssertionCount(assertionCount);
        report.setAssertionSuccessCount(assertionSuccess);
        execReportMapper.updateById(touch(report));
    }

    /** 置终态、结束时间与耗时；message 可写停止/失败说明。 */
    public void finish(ExecReportPO report, String status, String message) {
        LocalDateTime end = TimeUtils.now();
        LocalDateTime start = report.getStartTime() == null ? report.getCreateTime() : report.getStartTime();
        report.setStatus(status);
        report.setEndTime(end);
        report.setDurationMs(start == null ? 0L : Duration.between(start, end).toMillis());
        report.setMessage(abbreviate(message, MESSAGE_MAX));
        execReportMapper.updateById(touch(report));
    }

    private static ExecReportPO touch(ExecReportPO report) {
        report.setUpdateBy(CurrentUser.idOrSystem());
        report.setUpdateTime(TimeUtils.now());
        return report;
    }

    public void finishFailed(ExecReportPO report, String message) {
        finish(report, ExecReportPO.FAILED, message);
    }

    public ExecReportPO require(String reportId) {
        ExecReportPO report = reportId == null ? null : execReportMapper.selectById(reportId);
        if (report == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "报告不存在");
        }
        return report;
    }

    public ReportDTO get(String reportId) {
        ExecReportPO report = require(reportId);
        access.requireMember(report.getProjectId());
        return ReportDTO.of(report);
    }

    /** 步骤明细分页；报告页一次取 200 条，所以这里的页长上限放宽到 200。 */
    public PageResult<ReportStepDTO> steps(String reportId, Integer page, Integer pageSize) {
        ExecReportPO report = require(reportId);
        access.requireMember(report.getProjectId());
        PageQuery query = PageQuery.of(page, pageSize, null, 200);
        return Pages.of(execReportStepMapper, Wrappers.<ExecReportStepPO>lambdaQuery()
                        .eq(ExecReportStepPO::getReportId, reportId).orderByAsc(ExecReportStepPO::getSort), query)
                .map(ReportStepDTO::of);
    }

    /** 任务汇总报告。 */
    public TaskReportDTO taskReport(String taskId) {
        ExecTaskPO task = execTaskMapper.selectById(taskId);
        if (task == null) {
            throw new BizException(ErrorCode.TASK_NOT_FOUND);
        }
        access.requireMember(task.getProjectId());
        List<ExecReportPO> reports = execReportMapper.selectList(
                Wrappers.<ExecReportPO>lambdaQuery().eq(ExecReportPO::getTaskId, taskId)
                        .orderByAsc(ExecReportPO::getCreateTime));
        int assertionCount = 0;
        int assertionSuccess = 0;
        for (ExecReportPO report : reports) {
            assertionCount += report.getAssertionCount() == null ? 0 : report.getAssertionCount();
            assertionSuccess += report.getAssertionSuccessCount() == null ? 0 : report.getAssertionSuccessCount();
        }
        return new TaskReportDTO(task.getId(), task.getName(), task.getStatus(), task.getTotal(),
                task.getSuccess(), task.getFailed(), assertionCount, assertionSuccess,
                reports.stream().map(TaskReportDTO.ReportSummaryDTO::of).toList());
    }

    /** 截图只通过这里受控读取：先校验报告所属项目的成员关系，再按数据库里的相对路径取文件。 */
    public byte[] screenshot(String reportId, String stepId) {
        ExecReportPO report = require(reportId);
        access.requireMember(report.getProjectId());
        ExecReportStepPO step = stepId == null ? null : execReportStepMapper.selectById(stepId);
        if (step == null || !reportId.equals(step.getReportId())) {
            throw new BizException(ErrorCode.NOT_FOUND, "步骤不存在");
        }
        if (step.getScreenshotPath() == null || step.getScreenshotPath().isBlank()) {
            throw new BizException(ErrorCode.NOT_FOUND, "该步骤没有截图");
        }
        return screenshotService.read(step.getScreenshotPath());
    }

    /** 报告里的请求体/响应体入库前截断。 */
    private String store(String body) {
        int max = properties.getMaxStoreBytes();
        if (body == null || body.length() <= max) {
            return body;
        }
        return body.substring(0, max) + TRUNCATED_MARK;
    }

    public static boolean isTruncated(String stored) {
        return stored != null && stored.endsWith(TRUNCATED_MARK);
    }

    private ExecReportStepPO apiStep(ExecReportPO report, int sort, String name, StepResult result) {
        ExecReportStepPO step = new ExecReportStepPO();
        step.setId(IdUtils.uuid());
        step.setReportId(report.getId());
        step.setStepType(ExecReportStepPO.TYPE_API);
        step.setSort(sort);
        step.setName(name);
        if (result.request() != null) {
            step.setMethod(result.request().method());
            step.setUrl(result.request().url());
            step.setRequestHeaders(JsonUtils.toJson(result.request().headers()));
            step.setRequestBody(store(result.request().body()));
        }
        if (result.response() != null) {
            step.setResponseStatus(result.response().status());
            step.setResponseHeaders(JsonUtils.toJson(result.response().headers()));
            step.setResponseBody(store(result.response().body()));
        }
        step.setDurationMs(result.durationMs());
        step.setStatus(result.status());
        step.setAssertionResult(result.assertions() == null ? List.of() : result.assertions());
        step.setErrorMessage(abbreviate(result.errorMessage(), ERROR_MAX));
        LocalDateTime now = TimeUtils.now();
        String operator = CurrentUser.idOrSystem();
        step.setCreateBy(operator);
        step.setUpdateBy(operator);
        step.setCreateTime(now);
        step.setUpdateTime(now);
        return step;
    }

    public static String abbreviate(String text, int max) {
        if (text == null || text.length() <= max) {
            return text;
        }
        return text.substring(0, max) + "...";
    }
}
