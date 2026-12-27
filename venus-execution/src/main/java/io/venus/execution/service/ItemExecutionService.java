package io.venus.execution.service;

import io.venus.api.entity.po.ApiDefinitionPO;
import io.venus.api.service.ApiDefinitionService;
import io.venus.api.entity.po.ScenarioPO;
import io.venus.api.service.ScenarioService;
import io.venus.common.error.BizException;
import io.venus.common.error.ErrorCode;
import io.venus.common.template.VariableContext;
import io.venus.execution.engine.ApiRequestExecutor;
import io.venus.execution.engine.ScenarioRunner;
import io.venus.execution.dto.StepResult;
import io.venus.execution.entity.po.ExecReportPO;
import io.venus.execution.service.ReportService;
import io.venus.system.entity.po.EnvironmentPO;
import io.venus.ui.entity.po.UiCasePO;
import io.venus.ui.service.UiCaseService;
import io.venus.ui.entity.po.UiCaseStepPO;
import io.venus.ui.service.UiCaseStepService;
import io.venus.ui.e2e.UiCaseExecutor;
import io.venus.ui.dto.UiCaseResult;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.function.BooleanSupplier;
import io.venus.execution.entity.po.ExecTaskPO;
import io.venus.execution.entity.po.ExecTaskItemPO;

/** 执行一个任务项并写报告（详细设计 8.4）；返回已置终态的报告。 */
@Slf4j
@Service
public class ItemExecutionService {

    private final ReportService reportService;
    private final ApiRequestExecutor apiRequestExecutor;
    private final ApiDefinitionService apiDefinitionService;
    private final ScenarioService scenarioService;
    private final ScenarioRunner scenarioRunner;
    private final UiCaseService uiCaseService;
    private final UiCaseStepService uiCaseStepService;
    private final UiCaseExecutor uiCaseExecutor;

    public ItemExecutionService(ReportService reportService, ApiRequestExecutor apiRequestExecutor,
                                ApiDefinitionService apiDefinitionService, ScenarioService scenarioService,
                                ScenarioRunner scenarioRunner, UiCaseService uiCaseService,
                                UiCaseStepService uiCaseStepService, UiCaseExecutor uiCaseExecutor) {
        this.reportService = reportService;
        this.apiRequestExecutor = apiRequestExecutor;
        this.apiDefinitionService = apiDefinitionService;
        this.scenarioService = scenarioService;
        this.scenarioRunner = scenarioRunner;
        this.uiCaseService = uiCaseService;
        this.uiCaseStepService = uiCaseStepService;
        this.uiCaseExecutor = uiCaseExecutor;
    }

    public ExecReportPO execute(ExecTaskPO task, ExecTaskItemPO item, BooleanSupplier stopRequested) {
        ExecReportPO report = reportService.create(task, item);
        try {
            EnvironmentPO env = task.getEnvironmentSnapshot();
            switch (item.getResourceType()) {
                case ExecTaskService.TYPE_API -> {
                    ApiDefinitionPO def = apiDefinitionService.getForExecution(item.getResourceId());
                    StepResult result = apiRequestExecutor.execute(def, env, new VariableContext());
                    reportService.saveSingle(report, result);
                    reportService.finish(report, result.status(), result.errorMessage());
                }
                case ExecTaskService.TYPE_SCENARIO -> {
                    ScenarioPO scenario = scenarioService.getForExecution(item.getResourceId());
                    ScenarioRunner.Result result = scenarioRunner.run(scenario, task, report, stopRequested);
                    reportService.finish(report, result.status(), result.message());
                }
                case ExecTaskService.TYPE_UI_CASE -> {
                    UiCasePO uiCase = uiCaseService.getForExecution(item.getResourceId());
                    List<UiCaseStepPO> steps = uiCaseStepService.listEnabled(item.getResourceId());
                    UiCaseResult result = uiCaseExecutor.execute(uiCase, env, uiCase.getVariables(), report.getId());
                    reportService.saveUiSteps(report, result, steps);
                    reportService.finish(report, result.status(), result.message());
                }
                default -> throw new BizException(ErrorCode.INVALID_PARAM, "未知资源类型: " + item.getResourceType());
            }
        } catch (Exception e) {
            reportService.finishFailed(report, e.getMessage());
            throw e;
        }
        return report;
    }
}
