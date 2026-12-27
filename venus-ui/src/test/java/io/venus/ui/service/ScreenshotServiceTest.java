package io.venus.ui.service;

import io.venus.common.error.BizException;
import io.venus.common.error.ErrorCode;
import io.venus.ui.config.UiProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ScreenshotServiceTest {

    @TempDir
    Path temp;

    private UiProperties props;
    private ScreenshotService service;

    @BeforeEach
    void setUp() {
        props = new UiProperties();
        props.setScreenshotDir(temp.toString());
        props.setMaxScreenshotBytes(1024L);
        service = new ScreenshotService(props);
    }

    @Test
    void relativePathIsDatedAndNamespacedByReport() {
        assertThat(ScreenshotService.relativePath("r-1", 3, LocalDate.of(2026, 12, 13)))
                .isEqualTo("2026/12/13/r-1-step-3.png");
        assertThatThrownBy(() -> ScreenshotService.relativePath("../x", 1, LocalDate.now()))
                .isInstanceOf(BizException.class);
        assertThatThrownBy(() -> ScreenshotService.relativePath("r1", 0, LocalDate.now()))
                .isInstanceOf(BizException.class);
    }

    @Test
    void saveWritesFileAndReadReturnsIt() {
        byte[] bytes = {1, 2, 3};

        String relative = service.save(bytes, "r-1", 2, LocalDate.of(2026, 1, 2));

        assertThat(relative).isEqualTo("2026/01/02/r-1-step-2.png");
        assertThat(service.read(relative)).isEqualTo(bytes);
        assertThat(Files.isRegularFile(temp.resolve(relative))).isTrue();
    }

    @Test
    void emptyAndOversizedContentIsRejected() {
        assertThatThrownBy(() -> service.save(new byte[0], "r-1", 1))
                .isInstanceOf(BizException.class)
                .extracting(e -> ((BizException) e).errorCode())
                .isEqualTo(ErrorCode.SCREENSHOT_FAILED);
        assertThatThrownBy(() -> service.save(new byte[2048], "r-1", 1))
                .isInstanceOf(BizException.class).hasMessageContaining("超过上限");
    }

    @Test
    void traversalIsRejected() {
        for (String path : new String[]{"../x.png", "a/../../b.png", "/abs.png", "C:/x.png", "a//b.png", "a/./b.png"}) {
            assertThatThrownBy(() -> service.resolve(path)).as(path)
                    .isInstanceOf(BizException.class)
                    .extracting(e -> ((BizException) e).errorCode())
                    .isEqualTo(ErrorCode.INVALID_PARAM);
        }
    }

    @Test
    void missingFileIsNotFound() {
        assertThatThrownBy(() -> service.read("2026/01/01/none.png"))
                .isInstanceOf(BizException.class)
                .extracting(e -> ((BizException) e).errorCode())
                .isEqualTo(ErrorCode.NOT_FOUND);
    }

    @Test
    void deleteIgnoresMissingAndIllegalPaths() throws IOException {
        service.delete("2026/01/01/none.png");
        service.delete("../escape.png");

        String relative = service.save(new byte[]{1}, "r-1", 1);
        service.delete(relative);
        assertThat(Files.exists(temp.resolve(relative))).isFalse();
    }

    @Test
    void symlinkEscapingRootIsRejectedWhenSupported() throws IOException {
        Path outside = Files.createDirectories(temp.getParent().resolve("outside-" + System.nanoTime()));
        Files.write(outside.resolve("secret.png"), new byte[]{9});
        Path link = temp.resolve("2026");
        try {
            Files.createSymbolicLink(link, outside);
        } catch (IOException | UnsupportedOperationException e) {
            return; // Windows 无权限时跳过
        }
        assertThatThrownBy(() -> service.read("2026/secret.png")).isInstanceOf(BizException.class);
    }
}
