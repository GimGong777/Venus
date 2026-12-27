package io.venus.execution.engine;

import com.fasterxml.jackson.databind.JsonNode;
import io.venus.api.entity.po.ApiDefinitionPO;
import io.venus.common.error.BizException;
import io.venus.common.error.ErrorCode;
import io.venus.common.model.KeyValue;
import io.venus.common.template.VariableContext;
import io.venus.common.template.VariableResolver;
import io.venus.common.util.JsonUtils;
import io.venus.execution.config.ExecutionProperties;
import io.venus.system.entity.po.EnvironmentPO;
import io.venus.system.service.EnvironmentService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import javax.net.ssl.SSLException;
import java.io.IOException;
import java.net.ConnectException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpConnectTimeoutException;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.channels.UnresolvedAddressException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import io.venus.execution.dto.AssertionResult;
import io.venus.execution.dto.ExtractorResult;
import io.venus.execution.dto.RequestData;
import io.venus.execution.dto.ResponseData;
import io.venus.execution.dto.StepResult;

/**
 * 用 JDK HttpClient 执行一次接口请求。
 * 传输层的失败（变量未定义、连接失败、超时、响应超限）都转成 FAILED 的 StepResult，由报告落库。
 */
@Slf4j
@Component
public class HttpApiRequestExecutor implements ApiRequestExecutor {

    /** JDK HttpClient 自己管理的请求头，不允许用户设置。 */
    static final Set<String> PROTECTED_HEADERS =
            Set.of("host", "content-length", "connection", "transfer-encoding", "upgrade", "expect");
    private static final Pattern CHARSET = Pattern.compile("(?i)charset=\"?([\\w\\-:]+)");
    /** URI 协议前缀，如 ftp:、file:。 */
    private static final Pattern SCHEME = Pattern.compile("^[A-Za-z][A-Za-z0-9+.-]*:");
    /** 请求超时只覆盖到收到响应头，读响应体再给这段宽限。 */
    private static final long BODY_GRACE_MS = 2000;

    private final HttpClient httpClient;
    private final ExecutionProperties properties;
    private final AssertionEngine assertionEngine;
    private final ExtractorEngine extractorEngine;
    private final UriValidator uriValidator;

    public HttpApiRequestExecutor(HttpClient httpClient, ExecutionProperties properties,
                                  AssertionEngine assertionEngine, ExtractorEngine extractorEngine,
                                  UriValidator uriValidator) {
        this.httpClient = httpClient;
        this.properties = properties;
        this.assertionEngine = assertionEngine;
        this.extractorEngine = extractorEngine;
        this.uriValidator = uriValidator;
    }

    @Override
    public StepResult execute(ApiDefinitionPO def, EnvironmentPO env, VariableContext ctx) {
        long started = System.nanoTime();
        RequestData request = null;
        try {
            if (env != null && env.getVariables() != null) {
                ctx.putEnv(env.getVariables());
            }
            request = buildRequest(def, env, ctx);
            HttpResponse<byte[]> response = send(request, def.getTimeoutMs());
            long durationMs = elapsed(started);
            ResponseData data = new ResponseData(response.statusCode(),
                    flatten(response.headers().map()), decode(response), false);
            List<AssertionResult> assertions = assertionEngine.evaluate(data, durationMs, def.getAssertions());
            List<ExtractorResult> extractors = extractorEngine.extract(data, def.getExtractors(), ctx);
            // 没有断言时只要请求完成即视为成功，状态码由用户在断言里判断
            boolean passed = assertions.stream().allMatch(AssertionResult::passed)
                    && extractors.stream().allMatch(ExtractorResult::success);
            log.debug("[api] {} {} -> {} ({} ms)", request.method(), request.url(), data.status(), durationMs);
            return new StepResult(passed ? StepResult.SUCCESS : StepResult.FAILED,
                    passed ? null : summarize(assertions, extractors), request, data, durationMs, assertions, extractors);
        } catch (BizException e) {
            return StepResult.failed(request, e.getMessage(), elapsed(started));
        } catch (IllegalArgumentException e) {
            return StepResult.failed(request, "请求不合法: " + e.getMessage(), elapsed(started));
        }
    }

    private HttpResponse<byte[]> send(RequestData request, Integer timeoutMs) {
        long configured = timeoutMs == null ? properties.getRequestTimeout().toMillis() : timeoutMs;
        long timeout = Math.max(100, Math.min(configured, properties.getMaxTimeout().toMillis()));
        HttpRequest httpRequest = build(request, Duration.ofMillis(timeout));
        LimitedBodySubscriber subscriber = new LimitedBodySubscriber(properties.getMaxResponseBytes());
        CompletableFuture<HttpResponse<byte[]>> future = httpClient.sendAsync(httpRequest, info -> subscriber);
        try {
            return future.get(timeout + BODY_GRACE_MS, TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            future.cancel(true);
            throw new BizException(ErrorCode.EXECUTOR_ERROR, "请求超时");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            future.cancel(true);
            throw new BizException(ErrorCode.EXECUTOR_ERROR, "请求被中断");
        } catch (ExecutionException e) {
            // 响应超限时订阅者主动取消了流，HttpClient 报的是“Stream cancelled”，真实原因在订阅者里
            Throwable cause = subscriber.failure() != null ? subscriber.failure() : rootCause(e);
            throw new BizException(ErrorCode.EXECUTOR_ERROR, describe(cause));
        }
    }

    private HttpRequest build(RequestData request, Duration timeout) {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(request.url())).timeout(timeout);
        for (Map.Entry<String, String> header : request.headers().entrySet()) {
            try {
                builder.header(header.getKey(), header.getValue());
            } catch (IllegalArgumentException e) {
                throw new BizException(ErrorCode.EXECUTOR_ERROR,
                        "请求头不合法: " + header.getKey() + "（Header 值只允许 ISO-8859-1 字符，中文请先做 URL 编码）");
            }
        }
        String body = request.body();
        if (body == null || body.isEmpty()) {
            builder.method(request.method(), HttpRequest.BodyPublishers.noBody());
        } else {
            builder.method(request.method(), HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8));
        }
        return builder.build();
    }

    /** 组装实际请求：解析变量、拼 URL、合并环境 Header 与接口 Header、按 bodyType 组请求体。 */
    RequestData buildRequest(ApiDefinitionPO def, EnvironmentPO env, VariableContext ctx) {
        String path = VariableResolver.resolve(def.getPath(), ctx);
        if (path == null || path.isBlank()) {
            throw new BizException(ErrorCode.EXECUTOR_ERROR, "接口路径为空");
        }
        boolean absolute = isAbsoluteUrl(path);
        if (!absolute && SCHEME.matcher(path).find()) {
            // 带了其它协议前缀（ftp://、file:// 等），不能当成相对路径去拼 baseUrl
            throw new BizException(ErrorCode.INVALID_PARAM, "仅支持 http/https 地址: " + path);
        }
        if (!absolute && (env == null || env.getBaseUrl() == null || env.getBaseUrl().isBlank())) {
            throw new BizException(ErrorCode.EXECUTOR_ERROR, "相对路径需要环境提供 baseUrl");
        }
        String url = absolute ? path.trim() : EnvironmentService.normalizeBaseUrl(env.getBaseUrl()) + path.trim();

        Map<String, String> headers = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        if (env != null && env.getHeaders() != null) {
            for (KeyValue kv : env.getHeaders()) {
                putHeader(headers, kv, ctx);
            }
        }
        for (KeyValue kv : nullToEmpty(def.getHeaders())) {
            putHeader(headers, kv, ctx);
        }

        String bodyType = def.getBodyType() == null ? "NONE" : def.getBodyType().toUpperCase(Locale.ROOT);
        String rawBody = "NONE".equals(bodyType) ? null : VariableResolver.resolve(def.getBody(), ctx);
        String body = switch (bodyType) {
            case "NONE" -> null;
            case "JSON" -> {
                headers.putIfAbsent("Content-Type", "application/json");
                yield rawBody;
            }
            case "FORM" -> {
                headers.putIfAbsent("Content-Type", "application/x-www-form-urlencoded");
                yield toForm(rawBody);
            }
            default -> rawBody;
        };

        List<String[]> query = new ArrayList<>();
        for (KeyValue kv : nullToEmpty(def.getQueryParams())) {
            if (kv == null || !kv.isEnabled() || kv.key() == null || kv.key().isBlank()) {
                continue;
            }
            String value = VariableResolver.resolve(kv.value(), ctx);
            query.add(new String[]{kv.key().trim(), value == null ? "" : value});
        }
        url = uriValidator.toHttpUri(appendQuery(url, query)).toString();
        return new RequestData(def.getMethod(), url, new LinkedHashMap<>(headers), body);
    }

    private static void putHeader(Map<String, String> headers, KeyValue kv, VariableContext ctx) {
        if (kv == null || !kv.isEnabled() || kv.key() == null || kv.key().isBlank()) {
            return;
        }
        String name = kv.key().trim();
        if (PROTECTED_HEADERS.contains(name.toLowerCase(Locale.ROOT))) {
            throw new BizException(ErrorCode.INVALID_PARAM, "不允许设置请求头: " + name);
        }
        // JDK HttpClient 不会自动解压，带上这个头只会得到读不懂的响应体
        if ("accept-encoding".equalsIgnoreCase(name)) {
            return;
        }
        String value = VariableResolver.resolve(kv.value(), ctx);
        headers.put(name, value == null ? "" : value);
    }

    /** FORM：请求体是 JSON 对象，转成 k=v&k2=v2。 */
    static String toForm(String body) {
        if (body == null || body.isBlank()) {
            return "";
        }
        JsonNode node;
        try {
            node = JsonUtils.readTree(body);
        } catch (IllegalArgumentException e) {
            throw new BizException(ErrorCode.EXECUTOR_ERROR, "FORM 请求体必须是 JSON 对象");
        }
        if (!node.isObject()) {
            throw new BizException(ErrorCode.EXECUTOR_ERROR, "FORM 请求体必须是 JSON 对象");
        }
        List<String> pairs = new ArrayList<>();
        for (Map.Entry<String, JsonNode> field : node.properties()) {
            JsonNode value = field.getValue();
            String text = value == null || value.isNull() ? ""
                    : value.isTextual() ? value.asText() : value.toString();
            pairs.add(formEncode(field.getKey()) + "=" + formEncode(text));
        }
        return String.join("&", pairs);
    }

    /** 追加 query 参数；已编码的地址不做二次编码。 */
    static String appendQuery(String url, List<String[]> params) {
        if (params.isEmpty()) {
            return url;
        }
        String query = params.stream()
                .map(p -> formEncode(p[0]) + "=" + formEncode(p[1]))
                .collect(Collectors.joining("&"));
        String base = url;
        String fragment = "";
        int hash = base.indexOf('#');
        if (hash >= 0) {
            fragment = base.substring(hash);
            base = base.substring(0, hash);
        }
        while (base.endsWith("?") || base.endsWith("&")) {
            base = base.substring(0, base.length() - 1);
        }
        return base + (base.contains("?") ? "&" : "?") + query + fragment;
    }

    public static boolean isAbsoluteUrl(String path) {
        String lower = path.toLowerCase(Locale.ROOT);
        return lower.startsWith("http://") || lower.startsWith("https://");
    }

    static String describe(Throwable cause) {
        if (cause instanceof ResponseTooLargeException e) {
            return "响应体超过 " + readableSize(e.limit()) + " 限制";
        }
        if (cause instanceof HttpTimeoutException) {
            return "请求超时";
        }
        if (cause instanceof ConnectException || cause instanceof UnresolvedAddressException) {
            return "连接失败: " + message(cause);
        }
        if (cause instanceof SSLException) {
            return "连接失败: TLS 握手失败（" + message(cause) + "）";
        }
        if (cause instanceof IOException) {
            return "连接失败: " + message(cause);
        }
        if (cause instanceof IllegalArgumentException) {
            return "请求不合法: " + message(cause);
        }
        return "请求失败: " + message(cause);
    }

    private static Throwable rootCause(Throwable throwable) {
        Throwable t = throwable;
        while ((t instanceof CompletionException || t instanceof ExecutionException) && t.getCause() != null) {
            t = t.getCause();
        }
        return t;
    }

    private static String message(Throwable throwable) {
        String message = throwable.getMessage();
        return message == null || message.isBlank() ? throwable.getClass().getSimpleName() : message;
    }

    static String readableSize(long bytes) {
        if (bytes >= 1024L * 1024L && bytes % (1024L * 1024L) == 0) {
            return (bytes / (1024L * 1024L)) + "MB";
        }
        if (bytes >= 1024L && bytes % 1024L == 0) {
            return (bytes / 1024L) + "KB";
        }
        return bytes + "B";
    }

    private static Map<String, String> flatten(Map<String, List<String>> headers) {
        Map<String, String> result = new LinkedHashMap<>();
        headers.forEach((name, values) -> {
            if (values != null && !values.isEmpty()) {
                result.put(name, String.join(", ", values));
            }
        });
        return result;
    }

    /** 按 Content-Type 的 charset 解码，缺省 UTF-8。 */
    static String decode(HttpResponse<byte[]> response) {
        Charset charset = StandardCharsets.UTF_8;
        String contentType = response.headers().firstValue("content-type").orElse(null);
        if (contentType != null) {
            Matcher matcher = CHARSET.matcher(contentType);
            if (matcher.find()) {
                try {
                    charset = Charset.forName(matcher.group(1));
                } catch (IllegalArgumentException ignored) {
                    // 未知字符集，按 UTF-8
                }
            }
        }
        return new String(response.body(), charset);
    }

    private static String summarize(List<AssertionResult> assertions, List<ExtractorResult> extractors) {
        List<String> parts = new ArrayList<>();
        for (AssertionResult assertion : assertions) {
            if (!assertion.passed() && assertion.message() != null) {
                parts.add(assertion.message());
            }
        }
        for (ExtractorResult extractor : extractors) {
            if (!extractor.success()) {
                parts.add("提取失败 " + extractor.name() + ": " + extractor.message());
            }
        }
        return parts.isEmpty() ? "断言未通过" : abbreviate(String.join("；", parts), 1000);
    }

    static String abbreviate(String text, int max) {
        if (text == null || text.length() <= max) {
            return text;
        }
        return text.substring(0, max) + "...";
    }

    private static String formEncode(String value) {
        return URLEncoder.encode(value == null ? "" : value, StandardCharsets.UTF_8);
    }

    private static long elapsed(long startedNanos) {
        return (System.nanoTime() - startedNanos) / 1_000_000;
    }

    private static <T> List<T> nullToEmpty(List<T> list) {
        return list == null ? List.of() : list;
    }
}
