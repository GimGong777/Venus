package io.venus.common.template;

import io.venus.common.error.BizException;
import io.venus.common.error.ErrorCode;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 解析 {{var}} 占位符；变量未定义直接抛错。 */
public final class VariableResolver {

    /** 变量名允许的字符（含内置变量的 $ 前缀）。 */
    public static final String NAME = "[A-Za-z0-9_.$-]+";

    private static final Pattern PATTERN = Pattern.compile("\\{\\{\\s*(" + NAME + ")\\s*\\}\\}");

    private VariableResolver() {
    }

    public static String resolve(String template, VariableContext ctx) {
        if (template == null) return null;
        Matcher m = PATTERN.matcher(template);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            String name = m.group(1);
            String value = ctx.get(name);
            if (value == null) throw new BizException(ErrorCode.EXECUTOR_ERROR, "变量未定义: " + name);
            m.appendReplacement(sb, Matcher.quoteReplacement(value));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    /** 模板中引用的全部变量名（去重，保持出现顺序）。 */
    public static List<String> names(String template) {
        LinkedHashSet<String> names = new LinkedHashSet<>();
        if (template == null) return List.of();
        Matcher m = PATTERN.matcher(template);
        while (m.find()) {
            names.add(m.group(1));
        }
        return new ArrayList<>(names);
    }
}
