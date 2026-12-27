package io.venus.ui.config;

import lombok.Data;
import lombok.ToString;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/** venus.ui.*：e2e 运行时、超时、回环转发与 AI 步骤配置，键名与默认值对应设计 3.1 的 application.yml。 */
@Data
@ConfigurationProperties(prefix = "venus.ui")
public class UiProperties {

    public static final String PROVIDER_ANTHROPIC = "anthropic";
    public static final String PROVIDER_OPENAI_COMPATIBLE = "openai-compatible";
    /** 回放缓存模式：read-write / read-only / off。 */
    public static final String CACHE_READ_WRITE = "read-write";
    public static final String CACHE_READ_ONLY = "read-only";
    public static final String CACHE_OFF = "off";

    /** 步骤与用例超时的下限（毫秒）。 */
    public static final int MIN_TIMEOUT_MS = 1000;

    private String runtimeDir = "./data/e2e/runtime";
    /** Node 可执行文件（^22.22.3 或 >=24.8.0）。 */
    private String nodeBin = "node";
    /** 默认步骤超时（actionTimeout / assertionTimeout）。 */
    private Duration timeout = Duration.ofSeconds(10);
    private Duration maxTimeout = Duration.ofSeconds(60);
    /** 默认单用例总超时。 */
    private Duration caseTimeout = Duration.ofSeconds(120);
    private Duration maxCaseTimeout = Duration.ofSeconds(300);
    private Integer maxStepsPerCase = 100;
    /** 获取 UI 执行锁的等待时间。 */
    private Duration lockWait = Duration.ofSeconds(30);
    /** 用例变量序列化上限（经环境变量注入）。 */
    private Integer maxVariablesBytes = 32768;
    private String screenshotDir = "./data/screenshots";
    private Long maxScreenshotBytes = 2097152L;
    private String locale = "zh-CN";
    private String timezone = "Asia/Shanghai";
    private LoopbackForward loopbackForward = new LoopbackForward();
    private Agent agent = new Agent();

    @Data
    public static class LoopbackForward {
        /** 非回环 HTTP 被测地址经 127.0.0.1 转发。 */
        private boolean enabled = true;
    }

    @Data
    public static class Agent {
        /** 是否允许 AI 步骤。 */
        private boolean enabled = false;
        /** anthropic / openai-compatible。 */
        private String provider = PROVIDER_ANTHROPIC;
        private String baseUrl = "";
        private String model = "";
        /** 只经环境变量传给子进程，不写文件。 */
        @ToString.Exclude
        private String apiKey = "";
        private String system = "你是严谨的测试执行员，按目标操作页面并核对结果。";
        /** 默认屏面说明，用例可用 agentContext 追加。 */
        private List<String> context = new ArrayList<>();
        private Integer maxSteps = 25;
        private Integer maxModelCalls = 25;
        private String cache = CACHE_READ_WRITE;
        private boolean strictCache = false;
    }

    public int timeoutMs() {
        return durationMs(timeout, 10_000);
    }

    public int maxTimeoutMs() {
        return durationMs(maxTimeout, 60_000);
    }

    public int caseTimeoutMs() {
        return durationMs(caseTimeout, 120_000);
    }

    public int maxCaseTimeoutMs() {
        return durationMs(maxCaseTimeout, 300_000);
    }

    public int lockWaitMs() {
        return durationMs(lockWait, 30_000);
    }

    public int maxStepsPerCaseOr(int fallback) {
        return maxStepsPerCase == null || maxStepsPerCase < 1 ? fallback : maxStepsPerCase;
    }

    public int maxVariablesBytesOr(int fallback) {
        return maxVariablesBytes == null || maxVariablesBytes < 1 ? fallback : maxVariablesBytes;
    }

    public long maxScreenshotBytesOr(long fallback) {
        return maxScreenshotBytes == null || maxScreenshotBytes < 1 ? fallback : maxScreenshotBytes;
    }

    /** Duration 转毫秒；null 或非正数时取默认值，避免配置缺省导致 0 超时。 */
    private static int durationMs(Duration value, int fallback) {
        if (value == null || value.isZero() || value.isNegative()) {
            return fallback;
        }
        long ms = value.toMillis();
        return (int) Math.min(ms, Integer.MAX_VALUE);
    }
}
