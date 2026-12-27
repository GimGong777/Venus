package io.venus.execution.engine;

import io.venus.api.dto.AssertionDef;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import io.venus.execution.dto.AssertionResult;
import io.venus.execution.dto.ResponseData;

class AssertionEngineTest {

    private final AssertionEngine engine = new AssertionEngine();

    private static ResponseData json(String body) {
        return new ResponseData(200, Map.of("Content-Type", "application/json", "X-Token", "abc"), body, false);
    }

    private static AssertionDef def(String type, String expression, String operator, String expected) {
        return new AssertionDef(type, expression, operator, expected);
    }

    private AssertionResult first(AssertionDef def, ResponseData resp) {
        return engine.evaluate(resp, 45L, List.of(def)).get(0);
    }

    @Test
    void noDefinitionsGivesNoResults() {
        assertThat(engine.evaluate(json("{}"), 1L, null)).isEmpty();
        assertThat(engine.evaluate(json("{}"), 1L, List.of())).isEmpty();
    }

    @Test
    void statusCodeEquals() {
        AssertionResult result = first(def("STATUS_CODE", null, "EQ", "200"), json("{}"));

        assertThat(result.passed()).isTrue();
        assertThat(result.actual()).isEqualTo("200");
    }

    @Test
    void statusCodeMismatchMessage() {
        ResponseData resp = new ResponseData(500, Map.of(), "{\"code\":500}", false);

        AssertionResult result = first(def("STATUS_CODE", null, "EQ", "200"), resp);

        assertThat(result.passed()).isFalse();
        assertThat(result.message()).isEqualTo("状态码期望 200，实际 500");
    }

    @Test
    void statusCodeNotEquals() {
        ResponseData resp = new ResponseData(500, Map.of(), "", false);

        assertThat(first(def("STATUS_CODE", null, "NE", "200"), resp).passed()).isTrue();
        assertThat(first(def("STATUS_CODE", null, "NE", "500"), resp).passed()).isFalse();
    }

    @Test
    void jsonPathEqualsComparesNumericallyWhenBothSidesAreNumbers() {
        ResponseData resp = json("{\"code\":0,\"price\":\"9.50\"}");

        assertThat(first(def("JSON_PATH", "$.code", "EQ", "0"), resp).passed()).isTrue();
        assertThat(first(def("JSON_PATH", "$.price", "EQ", "9.5"), resp).passed()).isTrue();
        assertThat(first(def("JSON_PATH", "$.price", "NE", "9.5"), resp).passed()).isFalse();
    }

    @Test
    void jsonPathGreaterThanAndLessThan() {
        ResponseData resp = json("{\"price\":\"9.50\",\"name\":\"Pen\"}");

        assertThat(first(def("JSON_PATH", "$.price", "GT", "9"), resp).passed()).isTrue();
        assertThat(first(def("JSON_PATH", "$.price", "LT", "9"), resp).passed()).isFalse();
        assertThat(first(def("JSON_PATH", "$.price", "LT", "10"), resp).passed()).isTrue();
        // 非数值无法做数值比较，判定失败
        assertThat(first(def("JSON_PATH", "$.name", "GT", "A"), resp).passed()).isFalse();
    }

    @Test
    void jsonPathMissingValue() {
        ResponseData resp = json("{\"code\":0}");

        AssertionResult eq = first(def("JSON_PATH", "$.none", "EQ", "1"), resp);
        assertThat(eq.passed()).isFalse();
        assertThat(eq.message()).contains("JSONPath 无结果");
        assertThat(first(def("JSON_PATH", "$.none", "EXISTS", null), resp).passed()).isFalse();
        assertThat(first(def("JSON_PATH", "$.code", "EXISTS", null), resp).passed()).isTrue();
    }

    @Test
    void jsonPathOnNonJsonBodyCountsAsMissing() {
        ResponseData resp = new ResponseData(200, Map.of(), "<html></html>", false);

        assertThat(first(def("JSON_PATH", "$.code", "EXISTS", null), resp).passed()).isFalse();
    }

    @Test
    void jsonPathContainsAndRegex() {
        ResponseData resp = json("{\"name\":\"John Smith\"}");

        assertThat(first(def("JSON_PATH", "$.name", "CONTAINS", "Smith"), resp).passed()).isTrue();
        assertThat(first(def("JSON_PATH", "$.name", "REGEX", "^J.*h$"), resp).passed()).isTrue();
        assertThat(first(def("JSON_PATH", "$.name", "REGEX", "["), resp).passed()).isFalse();
    }

    @Test
    void bodyContains() {
        ResponseData resp = json("{\"msg\":\"hello 世界\"}");

        assertThat(first(def("BODY_CONTAINS", null, "CONTAINS", "hello"), resp).passed()).isTrue();
        assertThat(first(def("BODY_CONTAINS", null, "CONTAINS", "hello"), resp).actual()).contains("hello");
        assertThat(first(def("BODY_CONTAINS", null, "NOT_CONTAINS", "bye"), resp).passed()).isTrue();
        assertThat(first(def("BODY_CONTAINS", null, "NOT_CONTAINS", "hello"), resp).passed()).isFalse();
    }

    @Test
    void headerLookupIsCaseInsensitive() {
        ResponseData resp = json("{}");

        assertThat(first(def("HEADER", "x-token", "EQ", "abc"), resp).passed()).isTrue();
        assertThat(first(def("HEADER", "X-Token", "CONTAINS", "b"), resp).passed()).isTrue();
        assertThat(first(def("HEADER", "X-Missing", "EXISTS", null), resp).passed()).isFalse();
        assertThat(first(def("HEADER", "X-Token", "EXISTS", null), resp).passed()).isTrue();
    }

    @Test
    void responseTimeCompare() {
        ResponseData resp = json("{}");
        AssertionResult lt = engine.evaluate(resp, 45L, List.of(def("RESPONSE_TIME", null, "LT", "100"))).get(0);
        AssertionResult gt = engine.evaluate(resp, 145L, List.of(def("RESPONSE_TIME", null, "GT", "100"))).get(0);

        assertThat(lt.passed()).isTrue();
        assertThat(lt.actual()).isEqualTo("45");
        assertThat(gt.passed()).isTrue();
    }

    @Test
    void unknownTypeOrOperatorFails() {
        assertThat(first(def("MAGIC", null, "EQ", "1"), json("{}")).passed()).isFalse();
        assertThat(first(def("STATUS_CODE", null, "GT", "1"), json("{}")).passed()).isFalse();
    }

    @Test
    void longActualValueIsAbbreviated() {
        ResponseData resp = json("{\"text\":\"" + "a".repeat(500) + "\"}");

        assertThat(first(def("JSON_PATH", "$.text", "EQ", "x"), resp).actual()).hasSizeLessThanOrEqualTo(204);
    }
}
