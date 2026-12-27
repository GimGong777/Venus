package io.venus.ui.e2e;

import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

/**
 * 启动并等待 e2e 子进程：环境变量白名单、输出落盘、硬超时与强杀。
 * UI 执行全局单飞，同一时刻最多一个在途进程；进程树（worker、chromium）在超时、停止与退出时都会被清理。
 */
@Slf4j
@Component
public class E2eProcessRunner {

    /** 允许继承的宿主环境变量（大小写不敏感）；其余变量（含 CI）一律不继承。 */
    static final Set<String> ENV_WHITELIST = Set.of(
            "PATH", "SYSTEMROOT", "COMSPEC", "TEMP", "TMP", "HOME", "USERPROFILE", "LOCALAPPDATA", "APPDATA",
            "PLAYWRIGHT_BROWSERS_PATH", "HTTP_PROXY", "HTTPS_PROXY", "NO_PROXY");
    private static final long POLL_MS = 200;
    /** 强杀后再等进程退出上限。 */
    private static final long EXIT_WAIT_MS = 5_000;

    /** 一次子进程调用的输入。 */
    public record Request(List<String> command, Path workDir, Map<String, String> env,
                          Path stdoutFile, Path stderrFile, Duration hardTimeout, Duration killGrace,
                          BooleanSupplier stopRequested) {
    }

    /** 子进程的结束方式。failure 非 null 表示进程没能启动（exitCode 无意义）。 */
    public record Outcome(Integer exitCode, boolean timedOut, boolean forced, String failure) {
        public boolean started() {
            return failure == null;
        }
    }

    /** 探测类调用的输出：stdout 与 stderr 合并后的文本。 */
    public record Captured(Integer exitCode, String output, boolean finished) {
    }

    /** 在途进程登记表：关闭钩子与停止请求用。 */
    private final Set<Tracked> live = new HashSet<>();

    /** 等待子进程结束；只在进程无法启动时返回 failure，其余情况以退出码或强杀标记表达。 */
    public Outcome run(Request req) {
        Process process;
        try {
            process = start(req.command(), req.workDir(), req.env(), req.stdoutFile(), req.stderrFile());
        } catch (IOException e) {
            return new Outcome(null, false, false, e.getMessage());
        }
        Tracked tracked = new Tracked(process, Instant.now());
        boolean timedOut = false;
        boolean forced = false;
        boolean interrupted = false;
        synchronized (live) {
            live.add(tracked);
        }
        long hardNanos = toNanos(req.hardTimeout(), Duration.ofMinutes(5));
        long graceNanos = toNanos(req.killGrace(), Duration.ofSeconds(10));
        long started = System.nanoTime();
        // 大于 0 表示已发出结束请求，到点仍未退出则强杀
        long graceDeadline = -1;
        try {
            while (process.isAlive()) {
                tracked.remember();
                long now = System.nanoTime();
                if (!timedOut && now - started >= hardNanos) {
                    timedOut = true;
                    log.warn("e2e 子进程超过硬超时 {} 毫秒，结束进程", hardNanos / 1_000_000);
                    // 先 destroy()：类 Unix 上是 SIGTERM，e2e 会写完报告以 130 退出
                    process.destroy();
                    graceDeadline = now + graceNanos;
                }
                if (graceDeadline < 0 && req.stopRequested().getAsBoolean()) {
                    log.info("收到停止请求，等待 e2e 子进程退出（{} 毫秒后仍未退出则强制结束）", graceNanos / 1_000_000);
                    graceDeadline = now + graceNanos;
                }
                if (graceDeadline > 0 && now >= graceDeadline) {
                    forced = true;
                    log.warn("e2e 子进程未在宽限期内退出，强制结束进程树");
                    killTree(process, tracked, true);
                    break;
                }
                try {
                    process.waitFor(POLL_MS, TimeUnit.MILLISECONDS);
                } catch (InterruptedException e) {
                    interrupted = true;
                    forced = true;
                    killTree(process, tracked, true);
                    break;
                }
            }
            if (forced) {
                awaitExit(process, EXIT_WAIT_MS);
            }
            // 进程已退出但仍存活的子孙（chromium 等）一并清理，避免泄漏
            tracked.remember();
            killLeftovers(tracked);
        } finally {
            synchronized (live) {
                live.remove(tracked);
            }
            if (interrupted) {
                Thread.currentThread().interrupt();
            }
        }
        Integer exit = process.isAlive() ? null : process.exitValue();
        return new Outcome(exit, timedOut, forced, null);
    }

    /** 探测类调用（node --version、doctor --json）：合并输出并限时，超时即强杀。 */
    public Captured capture(List<String> command, Path workDir, Map<String, String> env, Duration timeout) {
        Process process;
        try {
            process = start(command, workDir, env, null, null, true);
        } catch (IOException e) {
            return new Captured(null, "", false);
        }
        Tracked tracked = new Tracked(process, Instant.now());
        synchronized (live) {
            live.add(tracked);
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Thread reader = new Thread(() -> {
            try (InputStream in = process.getInputStream()) {
                in.transferTo(out);
            } catch (IOException ignored) {
                // 进程被结束时流会关闭，属正常情况
            }
        }, "e2e-output-reader");
        reader.setDaemon(true);
        reader.start();
        boolean finished;
        try {
            finished = process.waitFor(Math.max(1L, timeout.toMillis()), TimeUnit.MILLISECONDS);
            if (!finished) {
                killTree(process, tracked, true);
                awaitExit(process, EXIT_WAIT_MS);
            }
            reader.join(EXIT_WAIT_MS);
            tracked.remember();
            killLeftovers(tracked);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            killTree(process, tracked, true);
            finished = false;
        } finally {
            synchronized (live) {
                live.remove(tracked);
            }
        }
        Integer exit = process.isAlive() ? null : process.exitValue();
        return new Captured(exit, out.toString(StandardCharsets.UTF_8), finished);
    }

    /** 宿主环境里可以继承的变量，保留原始键名大小写（Windows 上是 Path 而不是 PATH）。 */
    public static Map<String, String> whitelistedEnv() {
        Map<String, String> env = new TreeMap<>();
        for (Map.Entry<String, String> entry : System.getenv().entrySet()) {
            if (ENV_WHITELIST.contains(entry.getKey().toUpperCase(Locale.ROOT))) {
                env.put(entry.getKey(), entry.getValue());
            }
        }
        return env;
    }

    /** 应用关闭钩子：销毁所有在途子进程。 */
    @PreDestroy
    public void destroyInFlight() {
        List<Tracked> snapshot;
        synchronized (live) {
            snapshot = new ArrayList<>(live);
        }
        for (Tracked tracked : snapshot) {
            killTree(tracked.process, tracked, true);
        }
    }

    private static Process start(List<String> command, Path workDir, Map<String, String> env,
                                  Path stdoutFile, Path stderrFile) throws IOException {
        return start(command, workDir, env, stdoutFile, stderrFile, false);
    }

    private static Process start(List<String> command, Path workDir, Map<String, String> env,
                                  Path stdoutFile, Path stderrFile, boolean mergeOutput) throws IOException {
        ProcessBuilder pb = new ProcessBuilder(command);
        if (workDir != null) {
            pb.directory(workDir.toFile());
        }
        pb.environment().clear();
        if (env != null) {
            pb.environment().putAll(env);
        }
        // stdin 接空设备：e2e 的交互开关（--step、screen.pause）在无终端时会直接拒绝。
        // Redirect.DISCARD 只能用于输出，这里用管道并在启动后立刻关闭写端。
        pb.redirectInput(ProcessBuilder.Redirect.PIPE);
        if (mergeOutput) {
            pb.redirectErrorStream(true);
        } else {
            pb.redirectOutput(redirect(stdoutFile, false));
            pb.redirectError(redirect(stderrFile, true));
        }
        Process process = pb.start();
        try {
            process.getOutputStream().close();
        } catch (IOException ignored) {
            // 子进程已退出时关闭会失败，忽略
        }
        return process;
    }

    private static ProcessBuilder.Redirect redirect(Path file, boolean append) throws IOException {
        if (file == null) {
            return ProcessBuilder.Redirect.DISCARD;
        }
        Path parent = file.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        return append ? ProcessBuilder.Redirect.appendTo(file.toFile()) : ProcessBuilder.Redirect.to(file.toFile());
    }

    private static void killTree(Process process, Tracked tracked, boolean forcibly) {
        if (process.isAlive()) {
            if (forcibly) {
                process.destroyForcibly();
            } else {
                process.destroy();
            }
        }
        for (ProcessHandle handle : tracked.snapshot()) {
            if (handle.isAlive()) {
                handle.destroyForcibly();
            }
        }
    }

    /** 只结束能确认是本次子进程树里启动的进程（启动时间早于父进程退出），避免误杀复用了 PID 的无关进程。 */
    private static void killLeftovers(Tracked tracked) {
        if (tracked.process.isAlive()) {
            return;
        }
        Instant parentExit = Instant.now();
        for (ProcessHandle handle : tracked.snapshot()) {
            Optional<Instant> startedAt = handle.info().startInstant();
            if (handle.isAlive() && startedAt.isPresent() && startedAt.get().isBefore(parentExit)
                    && !startedAt.get().isBefore(tracked.startedAt)) {
                log.info("清理残留的子进程 pid={}", handle.pid());
                handle.destroyForcibly();
            }
        }
    }

    private static void awaitExit(Process process, long timeoutMs) {
        try {
            process.waitFor(timeoutMs, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static long toNanos(Duration value, Duration fallback) {
        return value == null || value.isNegative() || value.isZero() ? fallback.toNanos() : value.toNanos();
    }

    /** 在途进程及其子孙：Windows 上父进程被结束后子孙不会自动退出，必须在父进程还活着时记下来。 */
    private static final class Tracked {
        private final Process process;
        private final Instant startedAt;
        private final Set<ProcessHandle> descendants = new HashSet<>();

        Tracked(Process process, Instant startedAt) {
            this.process = process;
            this.startedAt = startedAt;
        }

        /** 父进程存活期间持续记录子孙进程快照。 */
        void remember() {
            if (!process.isAlive()) {
                return;
            }
            try {
                synchronized (descendants) {
                    process.toHandle().descendants().forEach(descendants::add);
                }
            } catch (RuntimeException e) {
                // 进程刚好退出时枚举会失败，忽略
            }
        }

        List<ProcessHandle> snapshot() {
            synchronized (descendants) {
                return new ArrayList<>(descendants);
            }
        }
    }
}
