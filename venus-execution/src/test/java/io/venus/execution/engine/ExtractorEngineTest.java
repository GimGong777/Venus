package io.venus.execution.engine;

import io.venus.api.dto.ExtractorDef;
import io.venus.common.template.VariableContext;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import io.venus.execution.dto.ExtractorResult;
import io.venus.execution.dto.ResponseData;

class ExtractorEngineTest {

    private final ExtractorEngine engine = new ExtractorEngine();

    private static ResponseData json(String body) {
        return new ResponseData(200, Map.of("X-Token", "abc"), body, false);
    }

    private static ExtractorDef def(String name, String type, String expression, Boolean required) {
        return new ExtractorDef(name, type, expression, required);
    }

    private ExtractorResult first(ExtractorDef def, ResponseData resp, VariableContext ctx) {
        return engine.extract(resp, List.of(def), ctx).get(0);
    }

    @Test
    void noDefinitionsGivesNoResults() {
        assertThat(engine.extract(json("{}"), null, new VariableContext())).isEmpty();
    }

    @Test
    void jsonPathExtractsIntoContext() {
        VariableContext ctx = new VariableContext();

        ExtractorResult result = first(def("token", "JSON_PATH", "$.data.token", true),
                json("{\"data\":{\"token\":\"t-1\",\"n\":5}}"), ctx);

        assertThat(result.success()).isTrue();
        assertThat(result.value()).isEqualTo("t-1");
        assertThat(ctx.hasExtracted("token")).isTrue();
        assertThat(ctx.get("token")).isEqualTo("t-1");
    }

    @Test
    void jsonPathValuesAreStringified() {
        VariableContext ctx = new VariableContext();
        ResponseData resp = json("{\"n\":5,\"flag\":true,\"o\":{\"a\":1}}");

        assertThat(first(def("n", "JSON_PATH", "$.n", true), resp, ctx).value()).isEqualTo("5");
        assertThat(first(def("f", "JSON_PATH", "$.flag", true), resp, ctx).value()).isEqualTo("true");
        assertThat(first(def("o", "JSON_PATH", "$.o", true), resp, ctx).value()).isEqualTo("{\"a\":1}");
    }

    @Test
    void requiredJsonPathWithoutResultFails() {
        VariableContext ctx = new VariableContext();

        ExtractorResult result = first(def("x", "JSON_PATH", "$.none", true), json("{\"a\":1}"), ctx);

        assertThat(result.success()).isFalse();
        assertThat(result.value()).isNull();
        assertThat(result.message()).contains("JSONPath 无结果");
        assertThat(ctx.hasExtracted("x")).isFalse();
    }

    @Test
    void optionalJsonPathWithoutResultDoesNotFail() {
        ExtractorResult result = first(def("x", "JSON_PATH", "$.none", false), json("{\"a\":1}"), new VariableContext());

        assertThat(result.success()).isTrue();
        assertThat(result.value()).isNull();
    }

    @Test
    void requiredDefaultsToTrue() {
        ExtractorResult result = first(def("x", "JSON_PATH", "$.none", null), json("{}"), new VariableContext());

        assertThat(result.success()).isFalse();
    }

    @Test
    void regexUsesFirstCaptureGroup() {
        ExtractorResult result = first(def("t", "REGEX", "token=(\\w+);", true),
                new ResponseData(200, Map.of(), "token=abc123; other", false), new VariableContext());

        assertThat(result.success()).isTrue();
        assertThat(result.value()).isEqualTo("abc123");
    }

    @Test
    void regexWithoutCaptureGroupUsesWholeMatch() {
        ExtractorResult result = first(def("t", "REGEX", "abc\\d+", true),
                new ResponseData(200, Map.of(), "xx abc42 yy", false), new VariableContext());

        assertThat(result.value()).isEqualTo("abc42");
    }

    @Test
    void regexNoMatchFails() {
        ExtractorResult result = first(def("t", "REGEX", "zzz", true),
                new ResponseData(200, Map.of(), "abc", false), new VariableContext());

        assertThat(result.success()).isFalse();
        assertThat(result.message()).contains("正则无匹配");
    }

    @Test
    void invalidRegexFails() {
        ExtractorResult result = first(def("t", "REGEX", "[", true),
                new ResponseData(200, Map.of(), "abc", false), new VariableContext());

        assertThat(result.success()).isFalse();
        assertThat(result.message()).contains("正则不合法");
    }

    @Test
    void headerExtractionIsCaseInsensitive() {
        VariableContext ctx = new VariableContext();

        assertThat(first(def("h", "HEADER", "x-token", true), json("{}"), ctx).value()).isEqualTo("abc");
        assertThat(first(def("h", "HEADER", "X-Missing", true), json("{}"), ctx).success()).isFalse();
    }

    @Test
    void laterValueOverwritesEarlierOne() {
        VariableContext ctx = new VariableContext();

        List<ExtractorResult> results = engine.extract(json("{\"a\":1,\"b\":2}"), List.of(
                def("v", "JSON_PATH", "$.a", true),
                def("v", "JSON_PATH", "$.b", true)), ctx);

        assertThat(results).extracting(ExtractorResult::value).containsExactly("1", "2");
        assertThat(ctx.get("v")).isEqualTo("2");
    }

    @Test
    void unsupportedTypeFails() {
        ExtractorResult result = first(def("x", "XPATH", "//a", true), json("{}"), new VariableContext());

        assertThat(result.success()).isFalse();
        assertThat(result.message()).contains("不支持的提取器类型");
    }
}
