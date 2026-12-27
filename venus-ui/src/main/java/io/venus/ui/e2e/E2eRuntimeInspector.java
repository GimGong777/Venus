package io.venus.ui.e2e;

import com.fasterxml.jackson.databind.JsonNode;
import io.venus.common.error.BizException;
import io.venus.common.error.ErrorCode;
import io.venus.common.util.JsonUtils;
import io.venus.ui.config.UiProperties;
import io.venus.ui.dto.RuntimeCheck;
import io.venus.ui.dto.RuntimeStatus;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * UI 运行时探测（详细设计 8.10.6）：Node 版本、e2e 包版本与 CLI 入口、浏览器内核、模型配置。
 * 结果缓存 60 秒；warn 视为可用；探测失败不阻断 API 功能，只在执行 UI 用例时返回 7002。
 */
@Slf4j
@Component
public class E2eRuntimeInspector {

    /** Node 版本要求：^22.22.3 或 >=24.8.0（e2e 的 engines）。 */
    static final int MIN_MAJOR_22_MINOR = 22;
    static final int MIN_MAJOR_22_PATCH = 3;
    static final int MIN_MAJOR_24_MINOR = 8;
    private static final long CACHE_MS = 60_000;
    private static final Duration NODE_TIMEOUT = Duration.ofSeconds(10);
    private static final Duration DOCTOR_TIMEOUT = Duration.ofSeconds(60);

    private final UiProperties props;
    private final E2eWorkspaces workspaces;
    private final E2eConfigGenerator configGenerator;
    private final E2eProcessRunner runner;

    private volatile RuntimeStatus cached;
    private volatile long cachedAt;

    public E2eRuntimeInspector(UiProperties props, E2eWorkspaces workspaces,
                               E2eConfigGenerator configGenerator, E2eProcessRunner runner) {
        this.props = props;
        this.workspaces = workspaces;
        this.configGenerator = configGenerator;
        this.runner = runner;
    }

    /** 60 秒内复用上次结果。 */
    public RuntimeStatus inspect() {
        RuntimeStatus snapshot = cached;
        if (snapshot != null && System.currentTimeMillis() - cachedAt < CACHE_MS) {
            return snapshot;
        }
        RuntimeStatus status = doInspect();
        cached = status;
        cachedAt = System.currentTimeMillis();
        return status;
    }

    /** 执行前检查：不可用抛 7002；含 AI 步骤时模型也必须可用。 */
    public void requireReady(boolean withAgent) {
        RuntimeStatus status = inspect();
        if (!status.ready()) {
            throw new BizException(ErrorCode.UI_RUNTIME_UNAVAILABLE, "UI 运行时未就绪：" + reasons(status));
        }
        if (withAgent && !status.agentReady()) {
            throw new BizException(ErrorCode.UI_RUNTIME_UNAVAILABLE, "AI 步骤不可用：" + reasons(status));
        }
    }

    /** 供启动自检使用：只记日志，不抛异常。 */
    public void logStartupStatus() {
        try {
            RuntimeStatus status = inspect();
            if (status.ready()) {
                log.info("UI 运行时自检通过：node={} e2e={} 浏览器={}", status.nodeVersion(), status.e2eVersion(),
                        checkStatus(status, "browser"));
            } else {
                log.warn("UI 运行时未就绪，UI 用例执行将返回 7002：{}", reasons(status));
            }
        } catch (RuntimeException e) {
            log.warn("UI 运行时自检失败: {}", e.toString());
        }
    }

    private RuntimeStatus doInspect() {
        List<RuntimeCheck> checks = new ArrayList<>();
        String nodeVersion = null;
        String e2eVersion = null;

        // Node
        E2eProcessRunner.Captured node = runner.capture(List.of(props.getNodeBin(), "--version"), null,
                E2eProcessRunner.whitelistedEnv(), NODE_TIMEOUT);
        if (node.finished() && node.exitCode() != null && node.exitCode() == 0) {
            nodeVersion = node.output().trim();
            if (isSupportedNode(nodeVersion)) {
                checks.add(new RuntimeCheck("node", "Node.js", "pass", nodeVersion));
            } else {
                checks.add(new RuntimeCheck("node", "Node.js", "fail",
                        nodeVersion + " 不在支持范围（^22.22.3 或 >=24.8.0）"));
            }
        } else {
            checks.add(new RuntimeCheck("node", "Node.js", "fail", "未找到可执行的 " + props.getNodeBin()));
        }

        // e2e 包
        Path packageJson = workspaces.e2ePackageJson();
        if (Files.isRegularFile(packageJson)) {
            try {
                JsonNode pkg = JsonUtils.readTree(Files.readString(packageJson, StandardCharsets.UTF_8));
                e2eVersion = pkg.path("version").asText(null);
                String bin = pkg.path("bin").path("e2e").asText(null);
                if (bin == null) {
                    checks.add(new RuntimeCheck("e2e", "e2e 运行时", "fail", "package.json 缺少 bin.e2e"));
                } else {
                    checks.add(new RuntimeCheck("e2e", "e2e 运行时", "pass", e2eVersion));
                }
            } catch (IOException | IllegalArgumentException e) {
                checks.add(new RuntimeCheck("e2e", "e2e 运行时", "fail", "读取 package.json 失败: " + e.getMessage()));
            }
        } else {
            checks.add(new RuntimeCheck("e2e", "e2e 运行时", "fail",
                    "未安装（" + workspaces.runtimeDir() + " 下没有 node_modules/e2e）"));
        }

        // 浏览器内核：用最小工作区跑一次 doctor
        if (nodeVersion != null && e2eVersion != null) {
            checks.add(inspectBrowser());
        } else {
            checks.add(new RuntimeCheck("browser", "浏览器内核", "fail", "Node 或 e2e 未就绪，跳过浏览器检查"));
        }

        // 模型
        UiProperties.Agent agent = props.getAgent();
        if (!agent.isEnabled()) {
            checks.add(new RuntimeCheck("model", "模型", "warn", "AI 步骤未启用"));
        } else if (isBlank(agent.getBaseUrl()) || isBlank(agent.getModel()) || isBlank(agent.getApiKey())) {
            checks.add(new RuntimeCheck("model", "模型", "fail",
                    "缺少配置：VENUS_LLM_BASE_URL / VENUS_LLM_MODEL / VENUS_LLM_API_KEY"));
        } else {
            checks.add(new RuntimeCheck("model", "模型", "pass", agent.getProvider() + " / " + agent.getModel()));
        }

        // 模型不可用只影响 AI 步骤，不让整个运行时判为未就绪
        boolean ready = checks.stream()
                .filter(c -> !"model".equals(c.id()))
                .noneMatch(c -> "fail".equals(c.status()));
        return new RuntimeStatus(ready, agent.isEnabled(), nodeVersion, e2eVersion, checks);
    }

    /** doctor --json：browser 检查项 pass 已安装、warn 首次运行将下载、fail 不可用。 */
    private RuntimeCheck inspectBrowser() {
        Path workspace = workspaces.probeWorkspace();
        try {
            Files.createDirectories(workspace);
            Files.writeString(workspaces.configFile(workspace), configGenerator.generateProbe(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return new RuntimeCheck("browser", "浏览器内核", "fail", "创建自检工作区失败: " + e.getMessage());
        }
        List<String> command = List.of(props.getNodeBin(), cliPath(), "doctor", "--json",
                "--config", E2eWorkspaces.CONFIG_FILE);
        E2eProcessRunner.Captured captured = runner.capture(command, workspace,
                E2eProcessRunner.whitelistedEnv(), DOCTOR_TIMEOUT);
        if (!captured.finished() || captured.exitCode() == null) {
            return new RuntimeCheck("browser", "浏览器内核", "fail", "e2e doctor 执行超时或失败");
        }
        String json = extractJson(captured.output());
        if (json == null) {
            return new RuntimeCheck("browser", "浏览器内核", "fail", "e2e doctor 没有输出 JSON");
        }
        try {
            JsonNode report = JsonUtils.readTree(json);
            for (JsonNode check : report.path("checks")) {
                if ("browser".equals(check.path("id").asText())) {
                    String status = check.path("status").asText("fail");
                    String message = check.path("message").asText("");
                    if ("pass".equals(status) || "warn".equals(status)) {
                        return new RuntimeCheck("browser", "浏览器内核", "pass",
                                "pass".equals(status) ? "已安装" : ("首次运行将下载浏览器内核：" + message));
                    }
                    return new RuntimeCheck("browser", "浏览器内核", "fail", message.isEmpty() ? status : message);
                }
            }
            return new RuntimeCheck("browser", "浏览器内核", "warn", "doctor 未返回 browser 检查项");
        } catch (IllegalArgumentException e) {
            return new RuntimeCheck("browser", "浏览器内核", "fail", "解析 doctor 输出失败");
        }
    }

    /** e2e 的 CLI 入口从 package.json 的 bin.e2e 读取，不写死。 */
    private String cliPath() {
        Path packageJson = workspaces.e2ePackageJson();
        try {
            JsonNode pkg = JsonUtils.readTree(Files.readString(packageJson, StandardCharsets.UTF_8));
            String bin = pkg.path("bin").path("e2e").asText("./dist/cli/bin.js");
            return workspaces.nodeModulesDir().resolve("e2e").resolve(bin).normalize().toString();
        } catch (IOException | IllegalArgumentException e) {
            return workspaces.nodeModulesDir().resolve("e2e").resolve("dist/cli/bin.js").toString();
        }
    }

    /** doctor 可能先打印提示行，取第一段完整的 JSON 对象。 */
    static String extractJson(String output) {
        if (output == null) {
            return null;
        }
        int start = output.indexOf('{');
        int end = output.lastIndexOf('}');
        return start < 0 || end <= start ? null : output.substring(start, end + 1);
    }

    /** ^22.22.3 或 >=24.8.0。 */
    static boolean isSupportedNode(String version) {
        if (version == null) {
            return false;
        }
        Matcher m = Pattern.compile("v?(\\d+)\\.(\\d+)\\.(\\d+)").matcher(version.trim());
        if (!m.find()) {
            return false;
        }
        int major = Integer.parseInt(m.group(1));
        int minor = Integer.parseInt(m.group(2));
        int patch = Integer.parseInt(m.group(3));
        if (major == 22) {
            return minor > MIN_MAJOR_22_MINOR || (minor == MIN_MAJOR_22_MINOR && patch >= MIN_MAJOR_22_PATCH);
        }
        if (major == 24) {
            return minor >= MIN_MAJOR_24_MINOR;
        }
        return major > 24;
    }

    private static String reasons(RuntimeStatus status) {
        List<String> reasons = new ArrayList<>();
        for (RuntimeCheck check : status.checks()) {
            if ("fail".equals(check.status())) {
                reasons.add(check.label() + " " + check.message());
            }
        }
        return reasons.isEmpty() ? "未知原因" : String.join("；", reasons);
    }

    private static String checkStatus(RuntimeStatus status, String id) {
        return status.checks().stream().filter(c -> id.equals(c.id()))
                .map(RuntimeCheck::status).findFirst().orElse("unknown");
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
