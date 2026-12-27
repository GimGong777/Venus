package io.venus.ui.forward;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 非回环 HTTP 被测地址的本地回环转发（设计 8.10.4）：
 * Chromium ──http://127.0.0.1:{port}──▶ LoopbackForwarder ──http://被测主机──▶ 被测系统。
 * e2e 只接受回环主机的纯 http 地址，内网被测环境多是 http://，所以由平台内置转发；
 * 只用 JDK 自带的 HttpServer 与 HttpClient，不引入额外依赖。
 */
@Slf4j
public final class LoopbackForwarder implements AutoCloseable {

    /** 逐跳头与由 HttpClient 自行生成的头：不透传。 */
    private static final Set<String> REQUEST_EXCLUDED = Set.of(
            "host", "connection", "keep-alive", "proxy-connection", "proxy-authenticate", "proxy-authorization",
            "te", "trailer", "transfer-encoding", "upgrade", "content-length", "expect");
    private static final Set<String> RESPONSE_EXCLUDED = Set.of(
            "connection", "keep-alive", "proxy-connection", "te", "trailer", "transfer-encoding", "upgrade",
            "content-length");
    /** 请求体上限，超出直接回 413，避免上传大文件把内存打满。 */
    static final long MAX_BODY_BYTES = 64L * 1024 * 1024;
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
    private static final Duration REQUEST_TIMEOUT = Duration.ofMinutes(5);

    private final HttpServer server;
    private final ExecutorService executor;
    private final HttpClient client;
    /** 上游 Base URL，如 http://10.0.0.5:8080/app（路径不带末尾斜杠）。 */
    private final URI upstream;
    /** http://127.0.0.1:{port} */
    private final String loopbackOrigin;

    private LoopbackForwarder(HttpServer server, ExecutorService executor, URI upstream) {
        this.server = server;
        this.executor = executor;
        this.upstream = upstream;
        this.client = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .followRedirects(HttpClient.Redirect.NEVER)
                .connectTimeout(CONNECT_TIMEOUT)
                .build();
        this.loopbackOrigin = "http://127.0.0.1:" + server.getAddress().getPort();
    }

    /** 启动转发：只监听 127.0.0.1 的随机端口，上游固定为当次环境的 Base URL。 */
    public static LoopbackForwarder start(URI upstream) throws IOException {
        if (upstream == null || upstream.getScheme() == null || upstream.getRawAuthority() == null) {
            throw new IllegalArgumentException("上游地址必须是绝对 URL: " + upstream);
        }
        URI base = normalizeBase(upstream);
        AtomicInteger seq = new AtomicInteger();
        ThreadFactory threads = r -> {
            Thread t = new Thread(r, "ui-loopback-fwd-" + seq.incrementAndGet());
            t.setDaemon(true);
            return t;
        };
        ExecutorService executor = Executors.newCachedThreadPool(threads);
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 128);
        try {
            LoopbackForwarder forwarder = new LoopbackForwarder(server, executor, base);
            server.createContext("/", forwarder::handle);
            server.setExecutor(executor);
            server.start();
            return forwarder;
        } catch (RuntimeException e) {
            server.stop(0);
            executor.shutdownNow();
            throw e;
        }
    }

    /** 浏览器访问的回环地址，如 http://127.0.0.1:54321/app。 */
    public String baseUrl() {
        return loopbackOrigin + (upstream.getRawPath() == null ? "" : upstream.getRawPath());
    }

    public int port() {
        return server.getAddress().getPort();
    }

    public InetSocketAddress address() {
        return server.getAddress();
    }

    @Override
    public void close() {
        server.stop(0);
        executor.shutdownNow();
        client.close();
    }

    private void handle(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().getPath();
        try {
            byte[] body = readBounded(exchange.getRequestBody());
            if (body == null) {
                respond(exchange, 413, "request body too large for loopback forwarder");
                return;
            }
            URI target = target(exchange.getRequestURI());
            if (target == null) {
                respond(exchange, 400, "invalid request target");
                return;
            }
            HttpResponse<byte[]> response = send(exchange.getRequestMethod(), target, exchange.getRequestHeaders(), body);
            Headers out = exchange.getResponseHeaders();
            for (Map.Entry<String, List<String>> header : response.headers().map().entrySet()) {
                String name = header.getKey();
                String lower = name.toLowerCase(Locale.ROOT);
                if (RESPONSE_EXCLUDED.contains(lower)) {
                    continue;
                }
                for (String value : header.getValue()) {
                    if (lower.equals("set-cookie")) {
                        out.add("Set-Cookie", rewriteCookie(value));
                    } else if (lower.equals("location")) {
                        out.add("Location", rewriteLocation(value));
                    } else {
                        out.add(name, value);
                    }
                }
            }
            write(exchange, response.statusCode(), response.body());
        } catch (UpstreamFailure e) {
            log.warn("回环转发失败: {} {} ({})", exchange.getRequestMethod(), path, e.getMessage());
            respondQuietly(exchange, 502, "loopback forwarder: upstream unreachable");
        } catch (IOException e) {
            // 客户端中途断开属于正常情况（页面跳转、用例结束），不算错误
            log.debug("回环转发中断: {} ({})", path, e.getMessage());
        } catch (RuntimeException e) {
            log.warn("回环转发异常: {} ({})", path, e.toString());
            respondQuietly(exchange, 502, "loopback forwarder error");
        } finally {
            exchange.close();
        }
    }

    private HttpResponse<byte[]> send(String method, URI target, Headers requestHeaders, byte[] body)
            throws UpstreamFailure {
        String verb = method.toUpperCase(Locale.ROOT);
        HttpRequest.BodyPublisher publisher = body.length == 0
                ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofByteArray(body);
        HttpRequest.Builder builder = HttpRequest.newBuilder(target)
                .version(HttpClient.Version.HTTP_1_1)
                .timeout(REQUEST_TIMEOUT)
                .method(verb, publisher);
        for (Map.Entry<String, List<String>> header : requestHeaders.entrySet()) {
            String lower = header.getKey().toLowerCase(Locale.ROOT);
            // Host 由 HttpClient 按上游地址重新生成；去掉 Accept-Encoding，避免改写压缩内容
            if (REQUEST_EXCLUDED.contains(lower) || lower.equals("accept-encoding")) {
                continue;
            }
            for (String value : header.getValue()) {
                builder.header(header.getKey(), value);
            }
        }
        try {
            return client.send(builder.build(), HttpResponse.BodyHandlers.ofByteArray());
        } catch (IOException e) {
            throw new UpstreamFailure(e.getMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new UpstreamFailure("interrupted", e);
        }
    }

    /** 上游地址 = 上游 Base URL 的路径 + 浏览器请求的路径与查询串。 */
    private URI target(URI requestUri) {
        String basePath = upstream.getRawPath() == null ? "" : upstream.getRawPath();
        String path = requestUri.getRawPath() == null ? "" : requestUri.getRawPath();
        String query = requestUri.getRawQuery() == null ? "" : "?" + requestUri.getRawQuery();
        try {
            return new URI(scheme(upstream) + "://" + upstream.getRawAuthority() + basePath + path + query);
        } catch (URISyntaxException e) {
            return null;
        }
    }

    /** Location 指向上游时改写为回环地址；相对地址与其他主机的地址原样返回。 */
    String rewriteLocation(String location) {
        if (location == null) {
            return null;
        }
        String value = location.trim();
        URI parsed;
        try {
            // 协议相对地址（//host/path）按上游协议补全后再比较
            parsed = URI.create(value.startsWith("//") ? scheme(upstream) + ":" + value : value);
        } catch (IllegalArgumentException e) {
            return location;
        }
        if (!parsed.isAbsolute() || parsed.getRawAuthority() == null || !sameOrigin(parsed)) {
            return location;
        }
        String rest = (parsed.getRawPath() == null ? "" : parsed.getRawPath())
                + (parsed.getRawQuery() == null ? "" : "?" + parsed.getRawQuery())
                + (parsed.getRawFragment() == null ? "" : "#" + parsed.getRawFragment());
        return loopbackOrigin + rest;
    }

    /** 去掉 Domain 与 Secure：Cookie 要落在回环地址上，且经 http 回环访问不能带 Secure。 */
    static String rewriteCookie(String cookie) {
        if (cookie == null) {
            return null;
        }
        String[] parts = cookie.split(";", -1);
        StringBuilder sb = new StringBuilder(parts[0]);
        for (int i = 1; i < parts.length; i++) {
            String attribute = parts[i].trim();
            if (attribute.isEmpty()) {
                continue;
            }
            int eq = attribute.indexOf('=');
            String name = (eq < 0 ? attribute : attribute.substring(0, eq)).trim().toLowerCase(Locale.ROOT);
            if (name.equals("domain") || name.equals("secure")) {
                continue;
            }
            sb.append("; ").append(attribute);
        }
        return sb.toString();
    }

    private boolean sameOrigin(URI candidate) {
        return scheme(candidate).equalsIgnoreCase(scheme(upstream))
                && host(candidate).equalsIgnoreCase(host(upstream))
                && effectivePort(candidate) == effectivePort(upstream);
    }

    private static int effectivePort(URI uri) {
        if (uri.getPort() > 0) {
            return uri.getPort();
        }
        return "https".equalsIgnoreCase(scheme(uri)) ? 443 : 80;
    }

    private static String host(URI uri) {
        return uri.getHost() == null ? "" : uri.getHost();
    }

    /** 路径去掉全部末尾斜杠（含单独的 "/"），否则与请求路径拼接会出现 "//"。 */
    private static URI normalizeBase(URI upstream) {
        String path = upstream.getRawPath() == null ? "" : upstream.getRawPath();
        while (path.endsWith("/")) {
            path = path.substring(0, path.length() - 1);
        }
        try {
            return new URI(scheme(upstream) + "://" + upstream.getRawAuthority() + path);
        } catch (URISyntaxException e) {
            throw new IllegalArgumentException("上游地址不合法: " + upstream, e);
        }
    }

    private static byte[] readBounded(InputStream in) throws IOException {
        byte[] bytes = in.readNBytes((int) MAX_BODY_BYTES + 1);
        return bytes.length > MAX_BODY_BYTES ? null : bytes;
    }

    private static void write(HttpExchange exchange, int status, byte[] body) throws IOException {
        long length = body.length == 0 || status == 204 || status == 304 || status < 200 ? -1 : body.length;
        exchange.sendResponseHeaders(status, length);
        if (length > 0) {
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(body);
            }
        }
    }

    private static void respond(HttpExchange exchange, int status, String message) throws IOException {
        exchange.getResponseHeaders().set("Content-Type", "text/plain; charset=utf-8");
        write(exchange, status, message.getBytes(StandardCharsets.UTF_8));
    }

    /** 回错误响应时客户端可能已经断开，失败只记调试日志。 */
    private void respondQuietly(HttpExchange exchange, int status, String message) {
        try {
            respond(exchange, status, message);
        } catch (IOException e) {
            log.debug("回环转发错误响应未送达 ({})", e.getMessage());
        }
    }

    private static String scheme(URI uri) {
        return uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
    }

    private static final class UpstreamFailure extends Exception {
        UpstreamFailure(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
