package io.venus.ui.e2e;

import io.venus.common.error.BizException;
import io.venus.common.error.ErrorCode;
import io.venus.ui.config.UiProperties;
import io.venus.ui.dto.UiCaseResult;
import io.venus.ui.dto.UiStepResult;
import io.venus.ui.service.ScreenshotService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class E2eReportCollectorTest {

    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 1, 2, 3};

    @TempDir
    Path temp;

    private UiProperties props;
    private E2eWorkspaces workspaces;
    private ScreenshotService screenshots;
    private E2eReportCollector collector;
    private Path workspace;

    @BeforeEach
    void setUp() throws IOException {
        props = new UiProperties();
        props.setRuntimeDir(temp.resolve("runtime").toString());
        props.setScreenshotDir(temp.resolve("shots").toString());
        workspaces = new E2eWorkspaces(props);
        screenshots = new ScreenshotService(props);
        collector = new E2eReportCollector(workspaces, screenshots);
        workspace = workspaces.caseWorkspace("p1", "c1");
        Files.createDirectories(workspaces.artifactsRoot(workspace));
    }

    private void writeSteps(String... lines) throws IOException {
        Files.writeString(workspaces.stepsFile(workspace), String.join("\n", lines) + "\n", StandardCharsets.UTF_8);
    }

    private void writeReport(String json) throws IOException {
        Files.writeString(workspaces.reportFile(workspace), json, StandardCharsets.UTF_8);
    }

    private void writeScreenshot(String name) throws IOException {
        Path file = workspaces.artifactsRoot(workspace).resolve(name);
        Files.createDirectories(file.getParent());
        Files.write(file, PNG);
    }

    @Test
    void parsesStepRecordsAndMapsStatus() throws IOException {
        writeSteps(
                "{\"sort\":1,\"name\":\"打开\",\"action\":\"NAVIGATE\",\"selector\":null,\"status\":\"SUCCESS\",\"durationMs\":120,\"pageUrl\":\"http://h/\",\"screenshot\":null,\"error\":null}",
                "{\"sort\":2,\"name\":\"点击\",\"action\":\"CLICK\",\"selector\":\"CSS #go\",\"status\":\"FAILED\",\"durationMs\":30,\"pageUrl\":\"http://h/\",\"screenshot\":null,\"error\":\"LOCATOR_NOT_FOUND: no match\"}");
        writeReport("{\"schemaVersion\":\"report-1\",\"run\":{\"status\":\"failed\",\"exitCode\":1,\"durationMs\":999,\"errors\":[],\"results\":[]}}");

        UiCaseResult result = collector.collect(workspace, new E2eProcessRunner.Outcome(1, false, false, null), false, null);

        assertThat(result.status()).isEqualTo(UiCaseResult.FAILED);
        assertThat(result.durationMs()).isEqualTo(999);
        assertThat(result.steps()).hasSize(2);
        UiStepResult failed = result.steps().get(1);
        assertThat(failed.selector()).isEqualTo("CSS #go");
        assertThat(failed.success()).isFalse();
        assertThat(failed.errorMessage()).contains("LOCATOR_NOT_FOUND");
        assertThat(result.message()).contains("LOCATOR_NOT_FOUND");
    }

    @Test
    void debugModeReturnsBase64Screenshot() throws IOException {
        writeScreenshot("c1/step-2.png");
        writeSteps("{\"sort\":2,\"name\":\"点击\",\"action\":\"CLICK\",\"selector\":\"CSS #go\",\"status\":\"FAILED\","
                + "\"durationMs\":30,\"pageUrl\":null,\"screenshot\":\"c1/step-2.png\",\"error\":\"boom\"}");
        writeReport("{\"schemaVersion\":\"report-1\",\"run\":{\"status\":\"failed\",\"exitCode\":1,\"errors\":[],\"results\":[]}}");

        UiCaseResult result = collector.collect(workspace, new E2eProcessRunner.Outcome(1, false, false, null), false, null);

        String base64 = result.steps().get(0).screenshotBase64();
        assertThat(base64).startsWith("data:image/png;base64,");
        assertThat(result.steps().get(0).screenshotPath()).isNull();
    }

    @Test
    void formalModeSavesScreenshotToDisk() throws IOException {
        writeScreenshot("c1/step-2.png");
        writeSteps("{\"sort\":2,\"name\":\"点击\",\"action\":\"CLICK\",\"selector\":\"CSS #go\",\"status\":\"FAILED\","
                + "\"durationMs\":30,\"pageUrl\":null,\"screenshot\":\"c1/step-2.png\",\"error\":\"boom\"}");
        writeReport("{\"schemaVersion\":\"report-1\",\"run\":{\"status\":\"failed\",\"exitCode\":1,\"errors\":[],\"results\":[]}}");

        UiCaseResult result = collector.collect(workspace, new E2eProcessRunner.Outcome(1, false, false, null),
                false, "report-1");

        String relative = result.steps().get(0).screenshotPath();
        assertThat(relative).matches("\\d{4}/\\d{2}/\\d{2}/report-1-step-2\\.png");
        assertThat(screenshots.read(relative)).isEqualTo(PNG);
        assertThat(result.steps().get(0).screenshotBase64()).isNull();
    }

    @Test
    void stoppedRunIsReportedAsStopped() throws IOException {
        writeSteps("{\"sort\":1,\"name\":\"点击\",\"action\":\"CLICK\",\"selector\":\"CSS #a\",\"status\":\"FAILED\","
                + "\"durationMs\":1,\"pageUrl\":null,\"screenshot\":null,\"error\":\"VENUS_STOPPED\"}");
        writeReport("{\"schemaVersion\":\"report-1\",\"run\":{\"status\":\"failed\",\"exitCode\":1,\"errors\":[],\"results\":[]}}");

        UiCaseResult result = collector.collect(workspace, new E2eProcessRunner.Outcome(1, false, false, null), true, null);

        assertThat(result.status()).isEqualTo(UiCaseResult.FAILED);
        assertThat(result.message()).isEqualTo("任务已停止");
    }

    @Test
    void exitCodeZeroWithoutFailedStepsIsSuccess() throws IOException {
        writeSteps("{\"sort\":1,\"name\":\"打开\",\"action\":\"NAVIGATE\",\"selector\":null,\"status\":\"SUCCESS\","
                + "\"durationMs\":5,\"pageUrl\":\"http://h/\",\"screenshot\":null,\"error\":null}");
        writeReport("{\"schemaVersion\":\"report-1\",\"run\":{\"status\":\"passed\",\"exitCode\":0,\"errors\":[],\"results\":[]}}");

        UiCaseResult result = collector.collect(workspace, new E2eProcessRunner.Outcome(0, false, false, null), false, null);

        assertThat(result.status()).isEqualTo(UiCaseResult.SUCCESS);
        assertThat(result.message()).isNull();
    }

    @Test
    void reportErrorsBecomeMessage() throws IOException {
        writeSteps("{\"sort\":1,\"name\":\"x\",\"action\":\"NAVIGATE\",\"selector\":null,\"status\":\"FAILED\","
                + "\"durationMs\":1,\"pageUrl\":null,\"screenshot\":null,\"error\":\"x\"}");
        writeReport("{\"schemaVersion\":\"report-1\",\"run\":{\"status\":\"error\",\"exitCode\":2,"
                + "\"errors\":[{\"category\":\"configuration\",\"code\":\"INVALID_APP_URL\",\"message\":\"bad url\",\"retryable\":false}],\"results\":[]}}");

        UiCaseResult result = collector.collect(workspace, new E2eProcessRunner.Outcome(2, false, false, null), false, null);

        assertThat(result.status()).isEqualTo(UiCaseResult.FAILED);
        assertThat(result.message()).contains("INVALID_APP_URL").contains("bad url");
    }

    @Test
    void missingReportFailsWithExecutorError() {
        assertThatThrownBy(() -> collector.collect(workspace, new E2eProcessRunner.Outcome(2, false, false, null), false, null))
                .isInstanceOf(BizException.class)
                .extracting(e -> ((BizException) e).errorCode())
                .isEqualTo(ErrorCode.UI_EXECUTOR_ERROR);
    }

    @Test
    void hardTimeoutMapsToExecutionTimeout() {
        assertThatThrownBy(() -> collector.collect(workspace,
                new E2eProcessRunner.Outcome(null, true, true, null), false, null))
                .isInstanceOf(BizException.class)
                .extracting(e -> ((BizException) e).errorCode())
                .isEqualTo(ErrorCode.EXECUTION_TIMEOUT);
    }

    @Test
    void processStartFailureIsReported() {
        assertThatThrownBy(() -> collector.collect(workspace,
                new E2eProcessRunner.Outcome(null, false, false, "cannot run node"), false, null))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("cannot run node");
    }

    @Test
    void agentCacheDecisionsAreAttachedToAgentSteps() throws IOException {
        writeSteps("{\"sort\":1,\"name\":\"AI\",\"action\":\"AGENT_ACT\",\"selector\":null,\"status\":\"SUCCESS\","
                + "\"durationMs\":5,\"pageUrl\":null,\"screenshot\":null,\"error\":null}");
        writeReport("{\"schemaVersion\":\"report-1\",\"run\":{\"status\":\"passed\",\"exitCode\":0,\"errors\":[],"
                + "\"results\":[{\"attempts\":[{\"steps\":[{\"kind\":\"agent\",\"cache\":{\"mode\":\"self-finalized\","
                + "\"replayedActions\":3,\"totalActions\":5}}]}]}]}}");

        UiCaseResult result = collector.collect(workspace, new E2eProcessRunner.Outcome(0, false, false, null), false, null);

        assertThat(result.steps().get(0).log()).isEqualTo("cache=self-finalized replayed=3/5");
    }
}
