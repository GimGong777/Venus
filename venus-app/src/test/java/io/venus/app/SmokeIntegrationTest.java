package io.venus.app;

import com.fasterxml.jackson.databind.JsonNode;
import com.sun.net.httpserver.HttpServer;
import io.venus.common.util.JsonUtils;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** 冒烟链路：登录 → 建项目/环境/接口 → 调试。被测系统用测试内启动的回环 HTTP 服务充当。 */
class SmokeIntegrationTest extends IntegrationTestBase {

    private static HttpServer target;

    @Autowired
    private TestRestTemplate rest;

    @BeforeAll
    static void startTarget() throws IOException {
        target = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        byte[] body = "{\"code\":0,\"data\":{\"token\":\"t-1\"}}".getBytes(StandardCharsets.UTF_8);
        target.createContext("/ping", exchange -> {
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            try (var out = exchange.getResponseBody()) {
                out.write(body);
            }
        });
        target.start();
    }

    @AfterAll
    static void stopTarget() {
        target.stop(0);
    }

    @Test
    void anonymousRequestGets1002() {
        ResponseEntity<String> response = rest.getForEntity("/api/auth/me", String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(JsonUtils.readTree(response.getBody()).path("code").asInt()).isEqualTo(1002);
    }

    @Test
    void loginCreateResourcesAndDebug() {
        Map<String, Object> login = post(null, "/api/auth/login", mapOf("username", "admin", "password", "admin123"));
        String token = data(login).path("token").asText();
        assertThat(token).as("初始管理员由 AdminInitializer 创建").isNotBlank();

        assertThat(get(token, "/api/auth/me").path("username").asText()).isEqualTo("admin");

        String projectId = data(post(token, "/api/projects", mapOf("name", "测试项目"))).path("id").asText();
        String envId = data(post(token, "/api/projects/" + projectId + "/environments", mapOf(
                "name", "本地", "baseUrl", "http://127.0.0.1:" + target.getAddress().getPort()))).path("id").asText();
        String apiId = data(post(token, "/api/projects/" + projectId + "/apis", mapOf(
                "name", "ping", "method", "GET", "path", "/ping"))).path("id").asText();

        JsonNode debug = data(post(token, "/api/projects/" + projectId + "/debug",
                mapOf("environmentId", envId, "apiId", apiId)));

        assertThat(debug.path("status").asText())
                .as(debug.path("errorMessage").asText()).isEqualTo("SUCCESS");
        assertThat(debug.path("response").path("status").asInt()).isEqualTo(200);
    }

    private JsonNode data(Map<String, Object> response) {
        return JsonUtils.readTree(JsonUtils.toJson(response.get("data")));
    }

    private JsonNode get(String token, String path) {
        return JsonUtils.readTree(rest.exchange(path, HttpMethod.GET, new HttpEntity<>(headers(token)), String.class)
                .getBody()).path("data");
    }

    private Map<String, Object> post(String token, String path, Map<String, Object> body) {
        ResponseEntity<Map> response = rest.exchange(path, HttpMethod.POST,
                new HttpEntity<>(body, headers(token)), Map.class);
        assertThat(response.getStatusCode()).as(String.valueOf(response.getBody())).isEqualTo(HttpStatus.OK);
        Map<?, ?> envelope = response.getBody();
        assertThat(envelope.get("code")).as(String.valueOf(envelope)).isEqualTo(0);
        @SuppressWarnings("unchecked")
        Map<String, Object> result = (Map<String, Object>) envelope;
        return result;
    }

    private static HttpHeaders headers(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (token != null) {
            headers.setBearerAuth(token);
        }
        return headers;
    }

    private static Map<String, Object> mapOf(Object... kv) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            map.put((String) kv[i], kv[i + 1]);
        }
        return map;
    }
}
