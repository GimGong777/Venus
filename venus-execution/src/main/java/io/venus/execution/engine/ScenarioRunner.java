package io.venus.execution.engine;

import io.venus.api.entity.po.ApiDefinitionPO;
import io.venus.api.service.ApiDefinitionService;
import io.venus.api.entity.po.ScenarioPO;
import io.venus.api.service.ScenarioService;
import io.venus.api.entity.po.ScenarioStepPO;
import io.venus.common.error.BizException;
import io.venus.common.error.ErrorCode;
import io.venus.common.template.VariableContext;
import io.venus.execution.entity.po.ExecReportPO;
import io.venus.execution.service.ReportService;
import io.venus.execution.entity.po.ExecTaskPO;
import io.venus.system.entity.po.EnvironmentPO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.function.BooleanSupplier;
import io.venus.execution.dto.AssertionResult;
import io.venus.execution.dto.StepResult;

/** 场景执行（详细设计 8.9）：按顺序执行启用的步骤，变量在步骤间传递，逐步写报告。 */
@Slf4j
@Component
public class ScenarioRunner {

    public record Result(String status, String message) {
    }

    private final ApiRequestExecutor apiRequestExecutor;
    private final ApiDefinitionService apiDefinitionService;
    private final ScenarioService scenarioService;
    private final ReportService reportService;

    public ScenarioRunner(ApiRequestExecutor apiRequestExecutor, ApiDefinitionService apiDefinitionService,
                          ScenarioService scenarioService, ReportService reportService) {
        this.apiRequestExecutor = apiRequestExecutor;
        this.apiDefinitionService = apiDefinitionService;
        this.scenarioService = scenarioService;
        this.reportService = reportService;
    }

    public Result run(ScenarioPO scenario, ExecTaskPO task, ExecReportPO report, BooleanSupplier stopRequested) {
        EnvironmentPO env = task.getEnvironmentSnapshot();
        VariableContext ctx = new VariableContext();
        if (env != null) {
            ctx.putEnv(env.getVariables());
        }
        ctx.putScenario(scenario.getVariables());

        int requestCount = 0;
        int success = 0;
        int failed = 0;
        int assertionCount = 0;
        int assertionSuccess = 0;
        String interrupted = null;
        for (ScenarioStepPO step : scenarioService.listSteps(scenario.getId())) {
            if (!Boolean.TRUE.equals(step.getEnable())) {
                continue;
            }
            if (ScenarioStepPO.TYPE_DELAY.equals(step.getType())) {
                if (!sleep(step.getDelayMs())) {
                    interrupted = "执行被中断";
                    break;
                }
                continue;
            }
            // 停止检查点：每个步骤开始前
            if (stopRequested.getAsBoolean()) {
                break;
            }
            ApiDefinitionPO def = apiDefinitionService.getForExecution(step.getApiId());
            ctx.putStep(step.getVariables());
            StepResult result = apiRequestExecutor.execute(def, env, ctx);
            requestCount++;
            if (result.success()) {
                success++;
            } else {
                failed++;
            }
            assertionCount += result.assertions().size();
            assertionSuccess += result.assertions().stream().filter(AssertionResult::passed).count();
            reportService.saveScenarioStep(report, step, result);
            log.debug("[task={}] [item={}] [report={}] scenario step {} {} -> {}",
                    task.getId(), report.getTaskItemId(), report.getId(), step.getSort(), step.getName(), result.status());

            if (!result.success() && ScenarioPO.STOP.equals(scenario.getFailureStrategy())) {
                break;
            }
        }
        reportService.updateScenarioSummary(report, requestCount, success, failed, assertionCount, assertionSuccess);

        if (stopRequested.getAsBoolean()) {
            return new Result(StepResult.FAILED, "任务已停止");
        }
        if (interrupted != null) {
            return new Result(StepResult.FAILED, interrupted);
        }
        return new Result(failed > 0 ? StepResult.FAILED : StepResult.SUCCESS, null);
    }

    /** 固定等待；停止请求不会打断它（最长 60s），线程被中断时返回 false。 */
    private static boolean sleep(Integer delayMs) {
        try {
            Thread.sleep(delayMs == null ? 0 : Math.max(0, delayMs));
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }
}
