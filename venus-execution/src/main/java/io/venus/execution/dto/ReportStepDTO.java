package io.venus.execution.dto;

import io.venus.common.util.JsonUtils;
import io.venus.execution.dto.AssertionResult;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import io.venus.execution.entity.po.ExecReportStepPO;
import io.venus.execution.service.ReportService;

/** requestTruncated / responseTruncated：入库时请求体、响应体是否被截断（截断后的正文以“...[truncated]”结尾）。 */
public record ReportStepDTO(
        String id,
        String reportId,
        String stepType,
        Integer sort,
        String name,
        String method,
        String url,
        Map<String, String> requestHeaders,
        String requestBody,
        Integer responseStatus,
        Map<String, String> responseHeaders,
        String responseBody,
        String action,
        String selector,
        String pageUrl,
        String screenshotPath,
        String log,
        Long durationMs,
        String status,
        List<AssertionResult> assertionResult,
        String errorMessage,
        LocalDateTime createTime,
        boolean requestTruncated,
        boolean responseTruncated) {

    public static ReportStepDTO of(ExecReportStepPO s) {
        return new ReportStepDTO(s.getId(), s.getReportId(), s.getStepType(), s.getSort(), s.getName(),
                s.getMethod(), s.getUrl(), parseMap(s.getRequestHeaders()), s.getRequestBody(), s.getResponseStatus(),
                parseMap(s.getResponseHeaders()), s.getResponseBody(), s.getAction(), s.getSelector(), s.getPageUrl(),
                s.getScreenshotPath(), s.getLog(), s.getDurationMs(), s.getStatus(), s.getAssertionResult(),
                s.getErrorMessage(), s.getCreateTime(),
                ReportService.isTruncated(s.getRequestBody()), ReportService.isTruncated(s.getResponseBody()));
    }

    private static Map<String, String> parseMap(String json) {
        return json == null || json.isBlank() ? null : JsonUtils.toMap(json);
    }
}
