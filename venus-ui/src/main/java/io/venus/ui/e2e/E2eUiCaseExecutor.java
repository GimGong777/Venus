package io.venus.ui.e2e;

import io.venus.common.error.BizException;
import io.venus.common.error.ErrorCode;
import io.venus.common.template.VariableContext;
import io.venus.common.util.JsonUtils;
import io.venus.system.entity.po.EnvironmentPO;
import io.venus.ui.entity.po.UiCasePO;
import io.venus.ui.entity.po.UiCaseStepPO;
import io.venus.ui.service.UiCaseStepService;
import io.venus.ui.config.UiProperties;
import io.venus.ui.forward.LoopbackForwarder;
import io.venus.ui.enums.UiAction;
import io.venus.ui.dto.UiCaseResult;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

/**
 * e2e 执行器（详细设计 8.10 / 6.3.7）：取锁 → 校验地址（必要时启动回环转发）→ 生成工程 →
 * 调度子进程 → 回收结果；finally 清理临时产物、关闭转发器、释放锁。
 */
@Slf4j
@Component
public class E2eUiCaseExecutor implements UiCaseExecutor {

    /** 硬超时 = 用例总超时 + 60s；停止请求的宽限期。 */
    static final long HARD_TIMEOUT_MARGIN_MS = 60_000;
    static final long STOP_GRACE_MS = 10_000;
    private static final String CLI_FALLBACK = "dist/cli/bin.js";

    private final UiCaseStepService stepService;
    private final UiProperties props;
    private final E2eWorkspaces workspaces;
    private final E2eConfigGenerator configGenerator;
    private final E2eSpecGenerator specGenerator;
    private final E2eProcessRunner runner;
    private final E2eReportCollector collector;
    private final E2eRuntimeInspector inspector;
    private final UiExecutionLock lock;

    /** 在途的正式执行：requestStop 只作用于它（调试执行不受任务停止影响）。 */
    private final AtomicReference<RunState> activeFormalRun = new AtomicReference<>();

    public E2eUiCaseExecutor(UiCaseStepService stepService, UiProperties props, E2eWorkspaces workspaces,
                             E2eConfigGenerator configGenerator, E2eSpecGenerator specGenerator,
                             E2eProcessRunner runner, E2eReportCollector collector,
                             E2eRuntimeInspector inspector, UiExecutionLock lock) {
        this.stepService = stepService;
        this.props = props;
        this.workspaces = workspaces;
        this.configGenerator = configGenerator;
        this.specGenerator = specGenerator;
        this.runner = runner;
        this.collector = collector;
        this.inspector = inspector;
        this.lock = lock;
    }

    @Override
    public UiCaseResult execute(UiCasePO uiCase, EnvironmentPO env, Map<String, String> caseVariables, String reportId) {
        return execute(uiCase, stepService.listEnabled(uiCase.getId()), env, caseVariables, reportId);
    }

    @Override
    public UiCaseResult execute(UiCasePO uiCase, List<UiCaseStepPO> steps, EnvironmentPO env,
                                Map<String, String> caseVariables, String reportId) {
        List<UiCaseStepPO> enabled = enabledSteps(steps);
        if (enabled.isEmpty()) {
            throw new BizException(ErrorCode.INVALID_PARAM, "UI 用例没有启用的步骤");
        }
        boolean formal = reportId != null;
        boolean withAgent = enabled.stream()
                .anyMatch(s -> UiAction.parse(s.getAction()).map(UiAction::isAgent).orElse(false));
        if (!lock.tryAcquire(props.lockWaitMs())) {
            throw new BizException(ErrorCode.UI_EXECUTOR_BUSY, "UI 执行器忙，请稍后重试");
        }
        LoopbackForwarder forwarder = null;
        Path workspace = null;
        try {
            String caseId = uiCase.getId() == null ? UUID.randomUUID().toString() : uiCase.getId();
            UiTargetValidator.Target target = UiTargetValidator.validate(baseUrl(env),
                    props.getLoopbackForward().isEnabled());
            String appUrl;
            String identity = target.url();
            if (target.needsForward()) {
                forwarder = LoopbackForwarder.start(target.base());
                appUrl = forwarder.baseUrl();
                log.info("[ui-case={}] 非回环 http 被测地址经回环转发: {} -> {}", caseId, appUrl, identity);
            } else {
                appUrl = identity;
            }
            inspector.requireReady(withAgent);

            workspace = workspaces.caseWorkspace(uiCase.getProjectId(), caseId);
            Files.createDirectories(workspace);
            workspaces.resetRunArtifacts(workspace);
            int caseTimeout = clamp(uiCase.getCaseTimeoutMs(), props.caseTimeoutMs(), props.maxCaseTimeoutMs());
            writeFiles(workspace, uiCase, enabled, appUrl, identity, caseTimeout, withAgent);

            RunState state = new RunState(workspaces.stopFile(workspace));
            if (formal) {
                activeFormalRun.set(state);
            }
            Map<String, String> childEnv = childEnv(workspace, uiCase, env, caseVariables, withAgent, appUrl);
            List<String> command = command(uiCase, withAgent);
            E2eProcessRunner.Request request = new E2eProcessRunner.Request(
                    command, workspace, childEnv, workspaces.stdoutFile(workspace), workspaces.stderrFile(workspace),
                    Duration.ofMillis(caseTimeout + HARD_TIMEOUT_MARGIN_MS), Duration.ofMillis(STOP_GRACE_MS),
                    () -> state.stopped || Files.exists(state.stopFile));
            log.info("[ui-case={}] 开始执行 {} 个步骤，reportId={}，agent={}", caseId, enabled.size(), reportId, withAgent);
            E2eProcessRunner.Outcome outcome = runner.run(request);
            UiCaseResult result = collector.collect(workspace, outcome, state.stopped, reportId);
            log.info("[ui-case={}] 执行结束：status={} 步骤={} 退出码={}",
                    caseId, result.status(), result.steps().size(), outcome.exitCode());
            return result;
        } catch (IOException e) {
            throw new BizException(ErrorCode.UI_EXECUTOR_ERROR, "生成 e2e 工程失败: " + e.getMessage());
        } finally {
            activeFormalRun.set(null);
            if (workspace != null) {
                workspaces.cleanupAfterRun(workspace);
            }
            if (forwarder != null) {
                forwarder.close();
            }
            lock.release();
        }
    }

    /** 任务停止时调用：写停止标记（步骤之间生效），并让调度器在宽限期后强杀子进程。 */
    @Override
    public void requestStop() {
        RunState state = activeFormalRun.get();
        if (state == null) {
            return;
        }
        state.stopped = true;
        try {
            Files.writeString(state.stopFile, "stop", StandardCharsets.UTF_8);
        } catch (IOException e) {
            log.warn("写入停止标记失败: {} ({})", state.stopFile, e.getMessage());
        }
    }

    private void writeFiles(Path workspace, UiCasePO uiCase, List<UiCaseStepPO> steps, String appUrl, String identity,
                            int caseTimeout, boolean withAgent) throws IOException {
        String config = configGenerator.generate(new E2eConfigGenerator.Options(
                appUrl, identity, caseTimeout, withAgent));
        Files.writeString(workspaces.configFile(workspace), config, StandardCharsets.UTF_8);
        Path spec = workspaces.specFile(workspace);
        Files.createDirectories(spec.getParent());
        Files.writeString(spec, specGenerator.generate(uiCase, steps), StandardCharsets.UTF_8);
    }

    /** 子进程环境：白名单 + 平台强制变量 + 用例变量（值不写文件，除非超过环境变量长度上限）。 */
    private Map<String, String> childEnv(Path workspace, UiCasePO uiCase, EnvironmentPO env,
                                         Map<String, String> caseVariables, boolean withAgent, String appUrl)
            throws IOException {
        Map<String, String> childEnv = new LinkedHashMap<>(E2eProcessRunner.whitelistedEnv());
        childEnv.put("E2E_TELEMETRY_DISABLED", "1");
        childEnv.put("E2E_UPDATE_CHECK_DISABLED", "1");
        childEnv.put("NO_COLOR", "1");

        Map<String, String> variables = new LinkedHashMap<>();
        if (env != null && env.getVariables() != null) {
            variables.putAll(env.getVariables());
        }
        if (caseVariables != null) {
            variables.putAll(caseVariables);
        }
        // 内置变量最后写入：baseUrl 指向本次实际访问的地址（经回环转发时是转发地址），
        // 每次执行生成一次的动态变量，同一次执行内保持一致
        variables.put("baseUrl", appUrl);
        VariableContext builtins = new VariableContext();
        variables.put("$timestamp", builtins.get("$timestamp"));
        variables.put("$uuid", builtins.get("$uuid"));
        variables.put("$randomInt", builtins.get("$randomInt"));

        String json = JsonUtils.toJson(variables);
        int maxBytes = props.maxVariablesBytesOr(32_768);
        if (json.getBytes(StandardCharsets.UTF_8).length <= maxBytes) {
            childEnv.put("VENUS_VARS", json);
        } else {
            // 超出环境变量长度上限：写临时文件（执行后删除），prelude 会优先读它
            Path file = workspaces.varsFile(workspace);
            Files.writeString(file, json, StandardCharsets.UTF_8);
            childEnv.put("VENUS_VARS_FILE", file.toAbsolutePath().toString());
        }
        if (withAgent) {
            UiProperties.Agent agent = props.getAgent();
            childEnv.put("VENUS_LLM_BASE_URL", nullToEmpty(agent.getBaseUrl()));
            childEnv.put("VENUS_LLM_MODEL", nullToEmpty(agent.getModel()));
            childEnv.put("VENUS_LLM_API_KEY", nullToEmpty(agent.getApiKey()));
        }
        return childEnv;
    }

    /** 命令：node <cli> run tests/venus-case.e2e.ts --config e2e.config.ts --workers 1 --retries 0 --reporter json */
    private List<String> command(UiCasePO uiCase, boolean withAgent) {
        List<String> command = new ArrayList<>();
        command.add(props.getNodeBin());
        command.add(cliPath());
        command.add("run");
        command.add(E2eWorkspaces.SPEC_DIR + "/" + E2eWorkspaces.SPEC_FILE);
        command.add("--config");
        command.add(E2eWorkspaces.CONFIG_FILE);
        command.add("--workers");
        command.add("1");
        command.add("--retries");
        command.add("0");
        command.add("--reporter");
        command.add("json");
        if (!Boolean.TRUE.equals(uiCase.getHeadless())) {
            command.add("--headed");
        }
        UiProperties.Agent agent = props.getAgent();
        String cache = agent.getCache() == null ? UiProperties.CACHE_READ_WRITE : agent.getCache().trim();
        if (UiProperties.CACHE_OFF.equals(cache)) {
            command.add("--no-cache");
        } else if (withAgent && agent.isStrictCache()) {
            command.add("--strict-cache");
        }
        return command;
    }

    /** CLI 入口从 e2e 的 package.json 读取，不写死。 */
    private String cliPath() {
        Path packageJson = workspaces.e2ePackageJson();
        try {
            var pkg = JsonUtils.readTree(Files.readString(packageJson, StandardCharsets.UTF_8));
            String bin = pkg.path("bin").path("e2e").asText(CLI_FALLBACK);
            return workspaces.nodeModulesDir().resolve("e2e").resolve(bin).normalize().toString();
        } catch (IOException | IllegalArgumentException e) {
            return workspaces.nodeModulesDir().resolve("e2e").resolve(CLI_FALLBACK).toString();
        }
    }

    private static String baseUrl(EnvironmentPO env) {
        if (env == null || env.getBaseUrl() == null || env.getBaseUrl().isBlank()) {
            throw new BizException(ErrorCode.INVALID_PARAM, "执行 UI 用例必须指定带 baseUrl 的环境");
        }
        return env.getBaseUrl();
    }

    private static List<UiCaseStepPO> enabledSteps(List<UiCaseStepPO> steps) {
        if (steps == null) {
            return List.of();
        }
        List<UiCaseStepPO> enabled = new ArrayList<>();
        for (UiCaseStepPO step : steps) {
            if (step != null && !Boolean.FALSE.equals(step.getEnable())) {
                enabled.add(step);
            }
        }
        enabled.sort(java.util.Comparator.comparing(UiCaseStepPO::getSort,
                java.util.Comparator.nullsLast(java.util.Comparator.naturalOrder())));
        return enabled;
    }

    private static int clamp(Integer value, int fallback, int max) {
        if (value == null || value < UiProperties.MIN_TIMEOUT_MS) {
            return fallback;
        }
        return Math.min(value, max);
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    /** 在途正式执行的状态：停止标记文件与是否已请求停止。 */
    private static final class RunState {
        private final Path stopFile;
        private volatile boolean stopped;

        private RunState(Path stopFile) {
            this.stopFile = stopFile;
        }
    }
}
