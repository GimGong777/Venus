package io.venus.ui.e2e;

import com.fasterxml.jackson.databind.JsonNode;
import io.venus.common.error.BizException;
import io.venus.common.error.ErrorCode;
import io.venus.common.util.JsonUtils;
import io.venus.ui.dto.UiCaseResult;
import io.venus.ui.dto.UiStepResult;
import io.venus.ui.service.ScreenshotService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 结果回收（详细设计 8.10.5）：读 venus-steps.jsonl 得到平台口径的步骤结果，
 * 读 .e2e/report.json 取总状态、错误与 AI 步骤的回放决策，按需落盘或转 Base64 截图。
 */
@Slf4j
@Component
public class E2eReportCollector {

    static final String STOPPED_MARKER = "VENUS_STOPPED";
    private static final String DATA_URL_PREFIX = "data:image/png;base64,";

    private final E2eWorkspaces workspaces;
    private final ScreenshotService screenshots;

    public E2eReportCollector(E2eWorkspaces workspaces, ScreenshotService screenshots) {
        this.workspaces = workspaces;
        this.screenshots = screenshots;
    }

    /** 收集结果；reportId 非 null 表示正式执行（截图落盘），null 表示调试（截图转 Base64）。 */
    public UiCaseResult collect(Path workspace, E2eProcessRunner.Outcome outcome, boolean stopped, String reportId) {
        if (!outcome.started()) {
            throw new BizException(ErrorCode.UI_EXECUTOR_ERROR, "e2e 子进程启动失败: " + outcome.failure());
        }
        if (outcome.timedOut() && outcome.forced()) {
            throw new BizException(ErrorCode.EXECUTION_TIMEOUT, "UI 用例执行超时，子进程已被强制结束");
        }
        JsonNode report = readReport(workspace);
        if (report == null) {
            if (outcome.timedOut()) {
                throw new BizException(ErrorCode.EXECUTION_TIMEOUT, "UI 用例执行超时");
            }
            throw new BizException(ErrorCode.UI_EXECUTOR_ERROR,
                    "e2e 未生成报告（退出码 " + outcome.exitCode() + "），请查看用例工作区的 e2e-stderr.log");
        }
        int exitCode = outcome.exitCode() == null ? report.path("run").path("exitCode").asInt(-1) : outcome.exitCode();
        List<UiStepResult> steps = readSteps(workspace, reportId, report);
        String message = message(report, exitCode, stopped, steps);
        String status = exitCode == 0 && steps.stream().allMatch(UiStepResult::success)
                ? UiCaseResult.SUCCESS : UiCaseResult.FAILED;
        if (stopped) {
            status = UiCaseResult.FAILED;
            message = "任务已停止";
        }
        long durationMs = report.path("run").path("durationMs").asLong(0);
        String pageUrl = steps.isEmpty() ? null : steps.get(steps.size() - 1).pageUrl();
        return new UiCaseResult(status, message, durationMs, pageUrl, steps);
    }

    /** 读取步骤记录；截图按 reportId 决定落盘还是转 Base64。 */
    private List<UiStepResult> readSteps(Path workspace, String reportId, JsonNode report) {
        Path file = workspaces.stepsFile(workspace);
        if (!Files.isRegularFile(file)) {
            return List.of();
        }
        List<String> lines;
        try {
            lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        } catch (IOException e) {
            log.warn("读取步骤记录失败: {} ({})", file, e.getMessage());
            return List.of();
        }
        Map<Integer, String> cacheLogs = agentCacheLogs(workspace, report);
        List<UiStepResult> steps = new ArrayList<>(lines.size());
        for (String line : lines) {
            if (line == null || line.isBlank()) {
                continue;
            }
            JsonNode node;
            try {
                node = JsonUtils.readTree(line);
            } catch (IllegalArgumentException e) {
                log.warn("跳过无法解析的步骤记录: {}", abbreviate(line, 200));
                continue;
            }
            int sort = node.path("sort").asInt(steps.size() + 1);
            String action = node.path("action").asText("");
            String screenshotValue = node.path("screenshot").asText(null);
            String screenshotPath = null;
            String screenshotBase64 = null;
            if (screenshotValue != null && !screenshotValue.isBlank()) {
                byte[] bytes = readScreenshot(workspace, screenshotValue);
                if (bytes != null) {
                    if (reportId == null) {
                        screenshotBase64 = DATA_URL_PREFIX + Base64.getEncoder().encodeToString(bytes);
                    } else {
                        try {
                            screenshotPath = screenshots.save(bytes, reportId, sort);
                        } catch (BizException e) {
                            log.warn("截图保存失败（步骤 {}）: {}", sort, e.getMessage());
                        }
                    }
                }
            }
            steps.add(new UiStepResult(
                    sort,
                    node.path("name").asText(""),
                    action,
                    node.path("selector").asText(null),
                    node.path("status").asText(UiStepResult.FAILED),
                    node.path("durationMs").asLong(0),
                    node.path("pageUrl").asText(null),
                    screenshotPath,
                    screenshotBase64,
                    cacheLogs.get(sort),
                    node.path("error").asText(null)));
        }
        return steps;
    }

    /** 截图路径可能是绝对路径，也可能相对产物目录或工作区。 */
    private byte[] readScreenshot(Path workspace, String value) {
        Path path = Path.of(value);
        List<Path> candidates = new ArrayList<>();
        if (path.isAbsolute()) {
            candidates.add(path);
        } else {
            candidates.add(workspaces.artifactsRoot(workspace).resolve(value));
            candidates.add(workspace.resolve(value));
        }
        for (Path candidate : candidates) {
            try {
                if (Files.isRegularFile(candidate)) {
                    return Files.readAllBytes(candidate);
                }
            } catch (IOException e) {
                log.debug("读取截图失败: {} ({})", candidate, e.getMessage());
            }
        }
        log.debug("截图不存在: {}", value);
        return null;
    }

    /**
     * AI 步骤的回放决策：report.json 里 kind=agent 的步骤按出现顺序与平台侧的 AGENT_* 步骤一一对应。
     * 取 cache.mode 与 replayedActions/totalActions 写进步骤日志。
     */
    private Map<Integer, String> agentCacheLogs(Path workspace, JsonNode report) {
        Map<Integer, String> logs = new HashMap<>();
        if (report == null) {
            return logs;
        }
        List<JsonNode> agentSteps = new ArrayList<>();
        for (JsonNode result : report.path("run").path("results")) {
            for (JsonNode attempt : result.path("attempts")) {
                for (JsonNode step : attempt.path("steps")) {
                    if ("agent".equals(step.path("kind").asText())) {
                        agentSteps.add(step);
                    }
                }
            }
        }
        if (agentSteps.isEmpty()) {
            return logs;
        }
        // 平台步骤序号从 1 开始；按步骤记录里的 AGENT_* 顺序匹配
        Path stepsFile = workspaces.stepsFile(workspace);
        if (!Files.isRegularFile(stepsFile)) {
            return logs;
        }
        List<Integer> agentSorts = new ArrayList<>();
        try {
            for (String line : Files.readAllLines(stepsFile, StandardCharsets.UTF_8)) {
                if (line == null || line.isBlank()) {
                    continue;
                }
                JsonNode node = JsonUtils.readTree(line);
                if (node.path("action").asText("").startsWith("AGENT_")) {
                    agentSorts.add(node.path("sort").asInt());
                }
            }
        } catch (IOException | IllegalArgumentException e) {
            return logs;
        }
        for (int i = 0; i < agentSorts.size() && i < agentSteps.size(); i++) {
            JsonNode cache = agentSteps.get(i).path("cache");
            if (!cache.isMissingNode() && !cache.isNull()) {
                String mode = cache.path("mode").asText("");
                int replayed = cache.path("replayedActions").asInt(0);
                int total = cache.path("totalActions").asInt(0);
                logs.put(agentSorts.get(i), "cache=" + mode + " replayed=" + replayed + "/" + total);
            }
        }
        return logs;
    }

    private JsonNode readReport(Path workspace) {
        Path file = workspaces.reportFile(workspace);
        if (!Files.isRegularFile(file)) {
            return null;
        }
        try {
            return JsonUtils.readTree(Files.readString(file, StandardCharsets.UTF_8));
        } catch (IOException | IllegalArgumentException e) {
            log.warn("读取 e2e 报告失败: {} ({})", file, e.getMessage());
            return null;
        }
    }

    /** 失败说明：优先取报告里的错误，其次取失败步骤的错误。 */
    private String message(JsonNode report, int exitCode, boolean stopped, List<UiStepResult> steps) {
        if (stopped || steps.stream().anyMatch(s -> s.errorMessage() != null
                && s.errorMessage().contains(STOPPED_MARKER))) {
            return "任务已停止";
        }
        List<String> errors = new ArrayList<>();
        for (JsonNode error : report.path("run").path("errors")) {
            String text = error.path("code").asText("");
            String detail = error.path("message").asText("");
            errors.add(detail.isEmpty() ? text : (text.isEmpty() ? detail : text + ": " + detail));
        }
        if (!errors.isEmpty()) {
            return abbreviate(String.join("；", errors), 1000);
        }
        for (UiStepResult step : steps) {
            if (!step.success() && step.errorMessage() != null) {
                return abbreviate("步骤「" + step.name() + "」失败: " + step.errorMessage(), 1000);
            }
        }
        if (exitCode != 0) {
            return switch (exitCode) {
                case 2 -> "e2e 配置或策略错误（退出码 2）";
                case 3 -> "e2e 运行时不可用（退出码 3）";
                case 4 -> "e2e 内部错误（退出码 4）";
                case 130 -> "执行被中断（退出码 130）";
                default -> "e2e 执行失败（退出码 " + exitCode + "）";
            };
        }
        return null;
    }

    private static String abbreviate(String text, int max) {
        if (text == null || text.length() <= max) {
            return text;
        }
        return text.substring(0, max) + "...";
    }
}
