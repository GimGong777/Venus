package io.venus.execution.engine;

import io.venus.api.dto.ExtractorDef;
import io.venus.common.template.VariableContext;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import io.venus.execution.dto.ExtractorResult;
import io.venus.execution.dto.ResponseData;

/**
 * 提取器（规则见详细设计 8.8）：成功提取的值写入上下文，供后续步骤使用；
 * required=true 且无结果时该条 success=false，步骤判为 FAILED。
 */
@Component
public class ExtractorEngine {

    public List<ExtractorResult> extract(ResponseData resp, List<ExtractorDef> defs, VariableContext ctx) {
        if (defs == null || defs.isEmpty()) {
            return List.of();
        }
        List<ExtractorResult> results = new ArrayList<>(defs.size());
        for (ExtractorDef def : defs) {
            if (def == null) {
                continue;
            }
            String value = null;
            String message = null;
            String expression = def.expression() == null ? "" : def.expression();
            switch (def.type() == null ? "" : def.type().trim().toUpperCase(Locale.ROOT)) {
                case "JSON_PATH" -> {
                    Object result = JsonPathSupport.read(resp.body(), expression);
                    value = result == JsonPathSupport.NO_VALUE ? null : JsonPathSupport.stringify(result);
                    if (value == null) {
                        message = "JSONPath 无结果";
                    }
                }
                case "REGEX" -> {
                    try {
                        Matcher matcher = Pattern.compile(expression).matcher(nvl(resp.body()));
                        if (matcher.find()) {
                            // 有捕获组取第 1 个，没有则取整个匹配
                            value = matcher.groupCount() >= 1 ? matcher.group(1) : matcher.group();
                        } else {
                            message = "正则无匹配";
                        }
                    } catch (PatternSyntaxException e) {
                        message = "正则不合法: " + e.getMessage();
                    }
                }
                case "HEADER" -> {
                    value = AssertionEngine.headerOf(resp.headers(), expression);
                    if (value == null) {
                        message = "响应头不存在: " + expression;
                    }
                }
                default -> message = "不支持的提取器类型: " + def.type();
            }
            boolean success = value != null || !def.isRequired();
            if (value != null) {
                ctx.putExtracted(def.name(), value);
            }
            // 非必填且无结果：不算失败，但把原因带回给用户
            results.add(new ExtractorResult(def.name(), value, success, message));
        }
        return results;
    }

    private static String nvl(String value) {
        return value == null ? "" : value;
    }
}
