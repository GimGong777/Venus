package io.venus.common.template;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 变量作用域（API 与 UI 共用）。取值优先级：提取变量 &gt; 步骤变量 &gt; 场景/用例变量 &gt; 环境变量 &gt; 内置变量。
 */
public class VariableContext {

    public static final String TIMESTAMP = "$timestamp";
    public static final String UUID_VAR = "$uuid";
    public static final String RANDOM_INT = "$randomInt";

    private final Map<String, String> env = new HashMap<>();
    private final Map<String, String> scenario = new HashMap<>();
    private final Map<String, String> step = new HashMap<>();
    private final Map<String, String> extracted = new HashMap<>();

    public void putEnv(Map<String, String> variables) {
        if (variables != null) {
            env.putAll(variables);
        }
    }

    public void putScenario(Map<String, String> variables) {
        if (variables != null) {
            scenario.putAll(variables);
        }
    }

    /** 步骤变量每次整体替换，避免泄漏到下一步。 */
    public void putStep(Map<String, String> variables) {
        step.clear();
        if (variables != null) {
            step.putAll(variables);
        }
    }

    public void putExtracted(String name, String value) {
        extracted.put(name, value);
    }

    public boolean hasExtracted(String name) {
        return extracted.containsKey(name);
    }

    public String get(String name) {
        if (extracted.containsKey(name)) return extracted.get(name);
        if (step.containsKey(name)) return step.get(name);
        if (scenario.containsKey(name)) return scenario.get(name);
        if (env.containsKey(name)) return env.get(name);
        return builtin(name);
    }

    public static boolean isBuiltin(String name) {
        return TIMESTAMP.equals(name) || UUID_VAR.equals(name) || RANDOM_INT.equals(name);
    }

    public static String builtin(String name) {
        return switch (name) {
            case TIMESTAMP -> String.valueOf(System.currentTimeMillis());
            case UUID_VAR -> UUID.randomUUID().toString();
            case RANDOM_INT -> String.valueOf(ThreadLocalRandom.current().nextInt(0, 1_000_000));
            default -> null;
        };
    }

    /** 环境变量与场景/用例变量合并后的视图（同名时后者优先），不含步骤与提取变量。 */
    public Map<String, String> merged() {
        Map<String, String> all = new LinkedHashMap<>(env);
        all.putAll(scenario);
        return all;
    }
}
