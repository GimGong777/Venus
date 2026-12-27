package io.venus.ui.service;

import io.venus.common.error.BizException;
import io.venus.common.error.ErrorCode;
import io.venus.common.util.TimeUtils;
import io.venus.ui.config.UiProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.regex.Pattern;

/** UI 截图的落盘、读取与删除；目录不静态暴露，只经鉴权接口读取，路径一律做规范化校验防目录穿越。 */
@Slf4j
@Service
public class ScreenshotService {

    private static final Pattern REPORT_ID = Pattern.compile("^[A-Za-z0-9-]{1,64}$");
    private static final DateTimeFormatter DAY_DIR = DateTimeFormatter.ofPattern("yyyy/MM/dd");

    private final UiProperties props;

    public ScreenshotService(UiProperties props) {
        this.props = props;
    }

    /** 截图根目录（绝对路径）。 */
    public Path root() {
        return Paths.get(props.getScreenshotDir()).toAbsolutePath().normalize();
    }

    /** 相对 screenshot-dir 的路径：yyyy/MM/dd/{reportId}-step-{sort}.png。 */
    public static String relativePath(String reportId, int sort, LocalDate date) {
        if (reportId == null || !REPORT_ID.matcher(reportId).matches()) {
            throw new BizException(ErrorCode.INVALID_PARAM, "报告 ID 不合法: " + reportId);
        }
        if (sort < 1) {
            throw new BizException(ErrorCode.INVALID_PARAM, "步骤序号必须从 1 开始: " + sort);
        }
        return DAY_DIR.format(date == null ? TimeUtils.now() : date) + "/" + reportId + "-step-" + sort + ".png";
    }

    /**
     * 保存一张截图并返回相对路径。
     *
     * @throws BizException 7003：内容为空、超过 max-screenshot-bytes 或写入失败
     */
    public String save(byte[] bytes, String reportId, int sort) {
        return save(bytes, reportId, sort, TimeUtils.now().toLocalDate());
    }

    public String save(byte[] bytes, String reportId, int sort, LocalDate date) {
        if (bytes == null || bytes.length == 0) {
            throw new BizException(ErrorCode.SCREENSHOT_FAILED, "截图内容为空");
        }
        long max = props.maxScreenshotBytesOr(2L * 1024 * 1024);
        if (bytes.length > max) {
            throw new BizException(ErrorCode.SCREENSHOT_FAILED,
                    "截图 " + bytes.length + " 字节，超过上限 " + max + " 字节");
        }
        String relative = relativePath(reportId, sort, date);
        Path target = resolve(relative);
        try {
            Files.createDirectories(target.getParent());
            Files.write(target, bytes);
        } catch (IOException e) {
            throw new BizException(ErrorCode.SCREENSHOT_FAILED, "截图写入失败: " + e.getMessage());
        }
        return relative;
    }

    /**
     * 读取截图。
     *
     * @throws BizException INVALID_PARAM：路径逃出截图目录；NOT_FOUND：文件不存在或不是普通文件
     */
    public byte[] read(String relativePath) {
        Path path = resolveExisting(relativePath);
        try {
            return Files.readAllBytes(path);
        } catch (IOException e) {
            throw new BizException(ErrorCode.NOT_FOUND, "截图读取失败");
        }
    }

    /** 删除截图；文件不存在时忽略。 */
    public void delete(String relativePath) {
        Path path;
        try {
            path = resolve(relativePath);
        } catch (BizException e) {
            log.warn("忽略不合法的截图路径: {}", relativePath);
            return;
        }
        try {
            Files.deleteIfExists(path);
        } catch (IOException e) {
            log.warn("删除截图失败: {} ({})", path, e.getMessage());
        }
    }

    /** 把相对路径解析到截图目录内；规范化后必须仍在根目录内。 */
    public Path resolve(String relativePath) {
        if (relativePath == null || relativePath.isBlank()) {
            throw new BizException(ErrorCode.INVALID_PARAM, "截图路径不能为空");
        }
        String normalized = relativePath.replace('\\', '/');
        if (normalized.startsWith("/") || normalized.contains("\u0000")) {
            throw new BizException(ErrorCode.INVALID_PARAM, "截图路径不合法");
        }
        for (String segment : normalized.split("/", -1)) {
            if (segment.isEmpty() || segment.equals(".") || segment.equals("..") || segment.contains(":")) {
                throw new BizException(ErrorCode.INVALID_PARAM, "截图路径不合法: " + relativePath);
            }
        }
        Path root = root();
        Path path;
        try {
            path = root.resolve(normalized).normalize();
        } catch (InvalidPathException e) {
            throw new BizException(ErrorCode.INVALID_PARAM, "截图路径不合法: " + relativePath);
        }
        if (!path.startsWith(root) || path.equals(root)) {
            throw new BizException(ErrorCode.INVALID_PARAM, "截图路径不合法: " + relativePath);
        }
        return path;
    }

    /** 读取用：除了词法上的规范化，再按真实路径（跟随符号链接）校验一次，防止目录内的符号链接指向外部。 */
    private Path resolveExisting(String relativePath) {
        Path path = resolve(relativePath);
        try {
            Path real = path.toRealPath();
            if (!real.startsWith(root().toRealPath())) {
                throw new BizException(ErrorCode.INVALID_PARAM, "截图路径不合法: " + relativePath);
            }
            if (!Files.isRegularFile(real)) {
                throw new BizException(ErrorCode.NOT_FOUND, "截图不存在");
            }
            return real;
        } catch (IOException e) {
            throw new BizException(ErrorCode.NOT_FOUND, "截图不存在");
        } catch (InvalidPathException e) {
            throw new BizException(ErrorCode.INVALID_PARAM, "截图路径不合法: " + relativePath);
        }
    }
}
