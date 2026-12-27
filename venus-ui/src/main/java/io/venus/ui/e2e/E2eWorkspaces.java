package io.venus.ui.e2e;

import io.venus.common.error.BizException;
import io.venus.common.error.ErrorCode;
import io.venus.ui.config.UiProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/**
 * e2e 运行时目录布局（设计 6.3.6）：工作区位于运行时目录之内，
 * Node 解析模块时向上就能找到 node_modules 里的 e2e 与 @e2e-dev/web。
 */
@Slf4j
@Component
public class E2eWorkspaces {

    public static final String WORKSPACES_DIR = "workspaces";
    public static final String PROBE_DIR = ".venus-probe";
    static final String CONFIG_FILE = "e2e.config.ts";
    static final String SPEC_DIR = "tests";
    static final String SPEC_FILE = "venus-case.e2e.ts";
    static final String STEPS_FILE = "venus-steps.jsonl";
    static final String STOP_FILE = "venus.stop";
    static final String VARS_FILE = "venus-vars.json";
    static final String STDOUT_FILE = "e2e-stdout.json";
    static final String STDERR_FILE = "e2e-stderr.log";
    /** e2e 默认的输出目录：report.json、results/、cache/ 都在其下。 */
    static final String OUTPUT_DIR = ".e2e";
    static final String RESULTS_DIR = "results";
    static final String REPORT_FILE = "report.json";

    private final UiProperties props;

    public E2eWorkspaces(UiProperties props) {
        this.props = props;
    }

    /** 运行时目录（绝对路径）。 */
    public Path runtimeDir() {
        return Paths.get(props.getRuntimeDir()).toAbsolutePath().normalize();
    }

    public Path nodeModulesDir() {
        return runtimeDir().resolve("node_modules");
    }

    /** e2e 包的 package.json；不存在说明运行时未安装。 */
    public Path e2ePackageJson() {
        return nodeModulesDir().resolve("e2e").resolve("package.json");
    }

    public Path caseWorkspacesDir(String projectId) {
        return runtimeDir().resolve(WORKSPACES_DIR).resolve(safeId(projectId, "projectId"));
    }

    /** 每个 UI 用例一个固定工作区：回放缓存的键包含用例文件路径，目录不能随执行变化。 */
    public Path caseWorkspace(String projectId, String caseId) {
        return caseWorkspacesDir(projectId).resolve(safeId(caseId, "caseId"));
    }

    /** 启动自检用的最小工作区。 */
    public Path probeWorkspace() {
        return runtimeDir().resolve(PROBE_DIR);
    }

    public Path configFile(Path workspace) {
        return workspace.resolve(CONFIG_FILE);
    }

    public Path specFile(Path workspace) {
        return workspace.resolve(SPEC_DIR).resolve(SPEC_FILE);
    }

    public Path stepsFile(Path workspace) {
        return workspace.resolve(STEPS_FILE);
    }

    public Path stopFile(Path workspace) {
        return workspace.resolve(STOP_FILE);
    }

    public Path varsFile(Path workspace) {
        return workspace.resolve(VARS_FILE);
    }

    public Path stdoutFile(Path workspace) {
        return workspace.resolve(STDOUT_FILE);
    }

    public Path stderrFile(Path workspace) {
        return workspace.resolve(STDERR_FILE);
    }

    public Path outputDir(Path workspace) {
        return workspace.resolve(OUTPUT_DIR);
    }

    public Path reportFile(Path workspace) {
        return outputDir(workspace).resolve(REPORT_FILE);
    }

    /** report.json 里产物路径的根目录：&lt;output&gt;/results。 */
    public Path artifactsRoot(Path workspace) {
        return outputDir(workspace).resolve(RESULTS_DIR);
    }

    public Path cacheDir(Path workspace) {
        return outputDir(workspace).resolve("cache");
    }

    /** 执行前清理上一次的步骤记录、停止标记与结果目录（保留回放缓存）。 */
    public void resetRunArtifacts(Path workspace) {
        deleteIfExists(stepsFile(workspace));
        deleteIfExists(stopFile(workspace));
        deleteIfExists(stdoutFile(workspace));
        deleteIfExists(varsFile(workspace));
        deleteRecursively(artifactsRoot(workspace));
    }

    /** 执行后清理：只删结果目录与临时文件，保留 report.json、stderr 日志与 .e2e/cache。 */
    public void cleanupAfterRun(Path workspace) {
        deleteRecursively(artifactsRoot(workspace));
        deleteIfExists(stdoutFile(workspace));
        deleteIfExists(varsFile(workspace));
    }

    /** 删除用例的工作区（含回放缓存）；删除用例时调用。失败只记日志，不影响接口结果。 */
    public boolean deleteCaseWorkspace(String projectId, String caseId) {
        return deleteRecursively(caseWorkspace(projectId, caseId));
    }

    public void deleteIfExists(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException e) {
            log.warn("删除文件失败: {} ({})", path, e.getMessage());
        }
    }

    /** 递归删除；Windows 上文件可能仍被占用，失败时重试几次，最终失败只记日志并返回 false。 */
    public boolean deleteRecursively(Path root) {
        if (root == null || !Files.exists(root)) {
            return true;
        }
        IOException last = null;
        for (int attempt = 1; attempt <= 3; attempt++) {
            try {
                List<Path> paths;
                // 先读完目录再删除：Windows 上目录句柄不关，目录本身删不掉
                try (Stream<Path> walk = Files.walk(root)) {
                    paths = walk.sorted(Comparator.reverseOrder()).toList();
                }
                for (Path p : paths) {
                    Files.deleteIfExists(p);
                }
                return true;
            } catch (IOException e) {
                last = e;
                try {
                    Thread.sleep(200L * attempt);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }
        log.warn("删除目录失败: {} ({})", root, last == null ? "" : last.getMessage());
        return false;
    }

    /** ID 会拼进文件路径，只放行安全字符，拒绝 . .. / \\ 这类会逃出工作区目录的值。 */
    static String safeId(String id, String what) {
        if (id == null || id.isBlank() || !id.matches("^[A-Za-z0-9_-][A-Za-z0-9_.-]{0,63}")) {
            throw new BizException(ErrorCode.INVALID_PARAM, what + " 不合法: " + id);
        }
        return id;
    }
}
