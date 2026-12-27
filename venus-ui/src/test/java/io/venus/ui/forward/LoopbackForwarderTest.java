package io.venus.ui.forward;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class LoopbackForwarderTest {

    private HttpServer upstream;
    private LoopbackForwarder forwarder;
    private final HttpClient client = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NEVER).connectTimeout(Duration.ofSeconds(5)).build();

    @BeforeEach
    void setUp() throws IOException {
        upstream = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        upstream.createContext("/redirect", exchange -> {
            exchange.getResponseHeaders().add("Location", baseUrl() + "/next");
            exchange.getResponseHeaders().add("Set-Cookie", "sid=abc; Domain=127.0.0.1; Secure; Path=/; HttpOnly");
            exchange.sendResponseHeaders(302, -1);
            exchange.close();
        });
        upstream.createContext("/next", exchange -> {
            byte[] body = "next".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        upstream.createContext("/echo", exchange -> {
            String host = exchange.getRequestHeaders().getFirst("Host");
            String custom = exchange.getRequestHeaders().getFirst("X-Custom");
            byte[] body = ("host=" + host + ";custom=" + custom).getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        upstream.start();
        forwarder = LoopbackForwarder.start(URI.create(baseUrl()));
    }

    private String baseUrl() {
        return "http://127.0.0.1:" + upstream.getAddress().getPort();
    }

    @AfterEach
    void tearDown() {
        if (forwarder != null) {
            forwarder.close();
        }
        upstream.stop(0);
    }

    private HttpResponse<String> get(String path) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(forwarder.baseUrl() + path)).GET().build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void listensOnLoopbackOnly() {
        assertThat(forwarder.address().getAddress().isLoopbackAddress()).isTrue();
        assertThat(forwarder.port()).isPositive();
        assertThat(forwarder.baseUrl()).startsWith("http://127.0.0.1:");
    }

    @Test
    void proxiesRequestsAndRewritesHost() throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(forwarder.baseUrl() + "/echo"))
                .header("X-Custom", "v1").GET().build();

        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("custom=v1");
        // Host 被改写为上游主机
        assertThat(response.body()).contains("host=127.0.0.1:" + upstream.getAddress().getPort());
    }

    @Test
    void locationIsRewrittenToLoopback() throws Exception {
        HttpResponse<String> response = get("/redirect");

        assertThat(response.statusCode()).isEqualTo(302);
        assertThat(response.headers().firstValue("Location").orElseThrow())
                .startsWith("http://127.0.0.1:" + forwarder.port())
                .endsWith("/next");
    }

    @Test
    void cookieDropsDomainAndSecure() throws Exception {
        String cookie = get("/redirect").headers().allValues("Set-Cookie").get(0);

        assertThat(cookie).contains("sid=abc").contains("Path=/").contains("HttpOnly");
        assertThat(cookie).doesNotContain("Domain").doesNotContain("Secure");
    }

    @Test
    void followedRedirectReachesUpstreamPage() throws Exception {
        HttpClient following = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).build();
        HttpResponse<String> response = following.send(
                HttpRequest.newBuilder(URI.create(forwarder.baseUrl() + "/redirect")).GET().build(),
                HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo("next");
    }

    @Test
    void rewriteLocationKeepsForeignAndRelativeUrls() {
        assertThat(forwarder.rewriteLocation("https://other.example.com/x"))
                .isEqualTo("https://other.example.com/x");
        assertThat(forwarder.rewriteLocation("/relative")).isEqualTo("/relative");
    }

    @Test
    void rewriteCookieKeepsOtherAttributes() {
        assertThat(LoopbackForwarder.rewriteCookie("a=1; Domain=x; Secure; SameSite=Lax"))
                .isEqualTo("a=1; SameSite=Lax");
        assertThat(LoopbackForwarder.rewriteCookie("a=1")).isEqualTo("a=1");
    }
}
