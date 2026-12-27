package io.venus.execution.engine;

import com.github.tomakehurst.wiremock.WireMockServer;
import io.venus.api.entity.po.ApiDefinitionPO;
import io.venus.api.dto.AssertionDef;
import io.venus.api.dto.ExtractorDef;
import io.venus.common.model.KeyValue;
import io.venus.common.template.VariableContext;
import io.venus.execution.config.ExecutionProperties;
import io.venus.system.entity.po.EnvironmentPO;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.ServerSocket;
import java.net.http.HttpClient;
import java.nio.charset.Charset;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.assertj.core.api.Assertions.assertThat;
import io.venus.execution.dto.AssertionResult;
import io.venus.execution.dto.StepResult;

/** 用 WireMock 充当被测系统，覆盖 HTTP 执行器的请求组装、断言、提取与各类失败。 */
class HttpApiRequestExecutorTest {

    private static final WireMockServer SERVER = new WireMockServer(options().dynamicPort());

    private ExecutionProperties properties;
    private HttpApiRequestExecutor executor;

    @BeforeAll
    static void startServer() {
        SERVER.start();
    }

    @AfterAll
    static void stopServer() {
        SERVER.stop();
    }

    @BeforeEach
    void setUp() {
        SERVER.resetAll();
        properties = new ExecutionProperties();
        properties.setConnectTimeout(Duration.ofSeconds(2));
        properties.setRequestTimeout(Duration.ofSeconds(2));
        executor = new HttpApiRequestExecutor(
                HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).build(),
                properties, new AssertionEngine(), new ExtractorEngine(), new UriValidator(false));
    }

    @Test
    void mergesEnvironmentAndApiHeadersAndAppendsQuery() {
        SERVER.stubFor(get(urlPathEqualTo("/users"))
                .willReturn(aResponse().withStatus(200).withHeader("Content-Type", "application/json")
                        .withBody("{\"code\":0,\"data\":{\"token\":\"t-1\"}}")));
        EnvironmentPO env = env();
        env.getHeaders().add(new KeyValue("Authorization", "Bearer t", true));
        env.getHeaders().add(new KeyValue("X-Off", "1", false));
        env.getVariables().put("id", "7");
        ApiDefinitionPO def = api("GET", "/users");
        def.getHeaders().add(new KeyValue("Accept", "application/json", true));
        def.getQueryParams().add(new KeyValue("id", "{{id}}", true));
        def.getQueryParams().add(new KeyValue("skip", "x", false));

        StepResult result = executor.execute(def, env, new VariableContext());

        assertThat(result.success()).as(result.errorMessage()).isTrue();
        assertThat(result.request().url()).isEqualTo(SERVER.baseUrl() + "/users?id=7");
        assertThat(result.response().status()).isEqualTo(200);
        SERVER.verify(getRequestedFor(urlPathEqualTo("/users"))
                .withQueryParam("id", equalTo("7"))
                .withHeader("Authorization", equalTo("Bearer t"))
                .withHeader("Accept", equalTo("application/json"))
                .withoutHeader("X-Off"));
    }

    @Test
    void trailingSlashesOfBaseUrlAreIgnored() {
        SERVER.stubFor(get(urlEqualTo("/ping")).willReturn(aResponse().withStatus(200)));
        EnvironmentPO env = env();
        env.setBaseUrl(env.getBaseUrl() + "//");

        StepResult result = executor.execute(api("GET", "/ping"), env, new VariableContext());

        assertThat(result.success()).as(result.errorMessage()).isTrue();
    }

    @Test
    void absolutePathIgnoresEnvironmentBaseUrl() {
        SERVER.stubFor(get(urlEqualTo("/abs")).willReturn(aResponse().withStatus(200)));

        StepResult result = executor.execute(api("GET", SERVER.baseUrl() + "/abs"), env(), new VariableContext());

        assertThat(result.success()).as(result.errorMessage()).isTrue();
        assertThat(result.request().url()).isEqualTo(SERVER.baseUrl() + "/abs");
    }

    @Test
    void assertionFailureFailsTheStep() {
        SERVER.stubFor(get(urlEqualTo("/boom")).willReturn(aResponse().withStatus(500).withBody("{\"code\":500}")));
        ApiDefinitionPO def = api("GET", "/boom");
        def.getAssertions().add(new AssertionDef("STATUS_CODE", null, "EQ", "200"));

        StepResult result = executor.execute(def, env(), new VariableContext());

        assertThat(result.success()).isFalse();
        assertThat(result.response().status()).isEqualTo(500);
        assertThat(result.assertions()).hasSize(1);
        assertThat(result.assertions().get(0).passed()).isFalse();
        assertThat(result.errorMessage()).isEqualTo("状态码期望 200，实际 500");
    }

    @Test
    void withoutAssertionsAnyCompletedRequestIsSuccess() {
        SERVER.stubFor(get(urlEqualTo("/not-found")).willReturn(aResponse().withStatus(404)));

        StepResult result = executor.execute(api("GET", "/not-found"), env(), new VariableContext());

        assertThat(result.success()).isTrue();
        assertThat(result.assertions()).isEmpty();
    }

    @Test
    void passesWhenAssertionsAndExtractorsSucceed() {
        SERVER.stubFor(get(urlEqualTo("/ok"))
                .willReturn(aResponse().withStatus(200).withHeader("Content-Type", "application/json")
                        .withBody("{\"data\":{\"token\":\"t-1\"}}")));
        ApiDefinitionPO def = api("GET", "/ok");
        def.getAssertions().add(new AssertionDef("STATUS_CODE", null, "EQ", "200"));
        def.getAssertions().add(new AssertionDef("JSON_PATH", "$.data.token", "EQ", "t-1"));
        def.getExtractors().add(new ExtractorDef("token", "JSON_PATH", "$.data.token", true));
        VariableContext ctx = new VariableContext();

        StepResult result = executor.execute(def, env(), ctx);

        assertThat(result.success()).as(result.errorMessage()).isTrue();
        assertThat(result.assertions()).extracting(AssertionResult::passed).containsExactly(true, true);
        assertThat(ctx.get("token")).isEqualTo("t-1");
    }

    @Test
    void requiredExtractorWithoutResultFailsTheStep() {
        SERVER.stubFor(get(urlEqualTo("/ok")).willReturn(aResponse().withStatus(200).withBody("{\"a\":1}")));
        ApiDefinitionPO def = api("GET", "/ok");
        def.getExtractors().add(new ExtractorDef("x", "JSON_PATH", "$.none", true));

        StepResult result = executor.execute(def, env(), new VariableContext());

        assertThat(result.success()).isFalse();
        assertThat(result.errorMessage()).contains("提取失败 x");
    }

    @Test
    void postJsonBodyWithDefaultContentType() {
        SERVER.stubFor(post(urlEqualTo("/items")).willReturn(aResponse().withStatus(201)));
        ApiDefinitionPO def = api("POST", "/items");
        def.setBodyType("JSON");
        def.setBody("{\"name\":\"{{name}}\"}");
        EnvironmentPO env = env();
        env.getVariables().put("name", "demo");

        StepResult result = executor.execute(def, env, new VariableContext());

        assertThat(result.success()).as(result.errorMessage()).isTrue();
        assertThat(result.request().headers()).containsEntry("Content-Type", "application/json");
        SERVER.verify(postRequestedFor(urlEqualTo("/items"))
                .withHeader("Content-Type", equalTo("application/json"))
                .withRequestBody(equalTo("{\"name\":\"demo\"}")));
    }

    @Test
    void formBodyIsUrlEncoded() {
        SERVER.stubFor(post(urlEqualTo("/form")).willReturn(aResponse().withStatus(200)));
        ApiDefinitionPO def = api("POST", "/form");
        def.setBodyType("FORM");
        def.setBody("{\"a\":\"1\",\"b\":\"中文 & x\",\"c\":2}");

        StepResult result = executor.execute(def, env(), new VariableContext());

        assertThat(result.success()).as(result.errorMessage()).isTrue();
        assertThat(result.request().headers()).containsEntry("Content-Type", "application/x-www-form-urlencoded");
        assertThat(result.request().body()).isEqualTo("a=1&b=%E4%B8%AD%E6%96%87+%26+x&c=2");
    }

    @Test
    void responseIsDecodedWithDeclaredCharset() {
        byte[] gbk = "中文OK".getBytes(Charset.forName("GBK"));
        SERVER.stubFor(get(urlEqualTo("/gbk"))
                .willReturn(aResponse().withStatus(200).withHeader("Content-Type", "text/plain; charset=GBK").withBody(gbk)));

        StepResult result = executor.execute(api("GET", "/gbk"), env(), new VariableContext());

        assertThat(result.response().body()).isEqualTo("中文OK");
    }

    @Test
    void redirectsAreFollowed() {
        SERVER.stubFor(get(urlEqualTo("/old")).willReturn(aResponse().withStatus(302).withHeader("Location", "/new")));
        SERVER.stubFor(get(urlEqualTo("/new")).willReturn(aResponse().withStatus(200).withBody("new")));

        StepResult result = executor.execute(api("GET", "/old"), env(), new VariableContext());

        assertThat(result.success()).as(result.errorMessage()).isTrue();
        assertThat(result.response().body()).isEqualTo("new");
    }

    @Test
    void timeoutIsReportedAsFailure() {
        SERVER.stubFor(get(urlEqualTo("/slow")).willReturn(aResponse().withStatus(200).withFixedDelay(1500)));
        ApiDefinitionPO def = api("GET", "/slow");
        def.setTimeoutMs(300);

        StepResult result = executor.execute(def, env(), new VariableContext());

        assertThat(result.success()).isFalse();
        assertThat(result.errorMessage()).isEqualTo("请求超时");
        assertThat(result.response()).isNull();
    }

    @Test
    void oversizedResponseIsRejected() {
        properties.setMaxResponseBytes(200);
        SERVER.stubFor(get(urlEqualTo("/big")).willReturn(aResponse().withStatus(200).withBody("x".repeat(5000))));

        StepResult result = executor.execute(api("GET", "/big"), env(), new VariableContext());

        assertThat(result.success()).isFalse();
        assertThat(result.errorMessage()).isEqualTo("响应体超过 200B 限制");
    }

    @Test
    void connectionFailureIsReportedAsFailure() throws Exception {
        // 先占用再释放一个端口，保证接下来连接它会被拒绝
        int closedPort;
        try (ServerSocket socket = new ServerSocket(0)) {
            closedPort = socket.getLocalPort();
        }

        StepResult result = executor.execute(api("GET", "http://127.0.0.1:" + closedPort + "/x"), null,
                new VariableContext());

        assertThat(result.success()).isFalse();
        assertThat(result.errorMessage()).startsWith("连接失败");
    }

    @Test
    void protectedHeadersAreRejected() {
        ApiDefinitionPO def = api("GET", "/x");
        def.getHeaders().add(new KeyValue("Host", "evil.example.com", true));

        StepResult result = executor.execute(def, env(), new VariableContext());

        assertThat(result.success()).isFalse();
        assertThat(result.errorMessage()).isEqualTo("不允许设置请求头: Host");
    }

    @Test
    void undefinedVariableFailsTheStep() {
        ApiDefinitionPO def = api("GET", "/x?p={{nope}}");

        StepResult result = executor.execute(def, env(), new VariableContext());

        assertThat(result.success()).isFalse();
        assertThat(result.errorMessage()).isEqualTo("变量未定义: nope");
    }

    @Test
    void relativePathWithoutEnvironmentFails() {
        StepResult result = executor.execute(api("GET", "/x"), null, new VariableContext());

        assertThat(result.success()).isFalse();
        assertThat(result.errorMessage()).contains("相对路径需要环境提供 baseUrl");
    }

    @Test
    void nonHttpSchemeIsRejected() {
        StepResult result = executor.execute(api("GET", "ftp://example.com/x"), env(), new VariableContext());

        assertThat(result.success()).isFalse();
        assertThat(result.errorMessage()).contains("仅支持 http/https");
    }

    @Test
    void appendQueryHandlesExistingQueryAndFragment() {
        assertThat(HttpApiRequestExecutor.appendQuery("http://h/a", List.<String[]>of())).isEqualTo("http://h/a");
        assertThat(HttpApiRequestExecutor.appendQuery("http://h/a?x=1", List.<String[]>of(new String[]{"y", "2"})))
                .isEqualTo("http://h/a?x=1&y=2");
        assertThat(HttpApiRequestExecutor.appendQuery("http://h/a?", List.<String[]>of(new String[]{"y", "2 3"})))
                .isEqualTo("http://h/a?y=2+3");
        assertThat(HttpApiRequestExecutor.appendQuery("http://h/a#top", List.<String[]>of(new String[]{"y", "中"})))
                .isEqualTo("http://h/a?y=%E4%B8%AD#top");
    }

    private static ApiDefinitionPO api(String method, String path) {
        ApiDefinitionPO def = new ApiDefinitionPO();
        def.setMethod(method);
        def.setPath(path);
        def.setBodyType("NONE");
        def.setTimeoutMs(2000);
        def.setHeaders(new ArrayList<>());
        def.setQueryParams(new ArrayList<>());
        def.setAssertions(new ArrayList<>());
        def.setExtractors(new ArrayList<>());
        return def;
    }

    private static EnvironmentPO env() {
        EnvironmentPO env = new EnvironmentPO();
        env.setId("env-1");
        env.setName("test");
        env.setBaseUrl(SERVER.baseUrl());
        env.setHeaders(new ArrayList<>());
        env.setVariables(new LinkedHashMap<>());
        env.setEnable(true);
        return env;
    }
}
