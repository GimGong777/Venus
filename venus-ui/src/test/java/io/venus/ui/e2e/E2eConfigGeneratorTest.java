package io.venus.ui.e2e;

import io.venus.ui.config.UiProperties;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class E2eConfigGeneratorTest {

    private final UiProperties props = new UiProperties();
    private final E2eConfigGenerator generator = new E2eConfigGenerator(props);

    @Test
    void withoutAgentHasNoModelImports() {
        String config = generator.generate(new E2eConfigGenerator.Options(
                "http://127.0.0.1:5000", "http://10.0.0.5:8080", 120_000, false));

        assertThat(config).doesNotContain("createAnthropic").doesNotContain("agents:");
        assertThat(config).contains("projectId: 'venus'")
                .contains("workers: 1")
                .contains("retries: 0")
                .contains("timeout: 180000")
                .contains("actionTimeout: 10000")
                .contains("  assertionTimeout: 10000")
                .contains("cache: \"read-write\"")
                .contains("app: { url: \"http://127.0.0.1:5000\", identity: \"http://10.0.0.5:8080\" }")
                .contains("browser: 'chromium'")
                .contains("locale: \"zh-CN\"")
                .contains("timezoneId: \"Asia/Shanghai\"");
    }

    @Test
    void anthropicProviderUsesLanguageModel() {
        props.getAgent().setEnabled(true);
        props.getAgent().setBaseUrl("https://llm.example.com");
        props.getAgent().setModel("claude-x");
        props.getAgent().setApiKey("sk-1");
        props.getAgent().setContext(java.util.List.of("第一行", "", "第二行"));

        String config = generator.generate(new E2eConfigGenerator.Options("http://127.0.0.1:1", "http://127.0.0.1:1", 60_000, true));

        assertThat(config).contains("import { createAnthropic } from '@ai-sdk/anthropic';")
                .contains("model: llm.languageModel(process.env.VENUS_LLM_MODEL)")
                .contains("context: \"第一行\\n第二行\"")
                .contains("maxSteps: 25")
                .contains("maxModelCalls: 25");
        // 端点、密钥、模型 ID 只经环境变量传入，不写进文件
        assertThat(config).doesNotContain("sk-1").doesNotContain("claude-x").doesNotContain("llm.example.com");
    }

    @Test
    void openAiCompatibleProviderUsesChatModel() {
        props.getAgent().setEnabled(true);
        props.getAgent().setProvider(UiProperties.PROVIDER_OPENAI_COMPATIBLE);

        String config = generator.generate(new E2eConfigGenerator.Options("http://127.0.0.1:1", "http://127.0.0.1:1", 60_000, true));

        assertThat(config).contains("import { createOpenAICompatible } from '@ai-sdk/openai-compatible';")
                .contains("name: 'venus'")
                .contains("model: llm.chatModel(process.env.VENUS_LLM_MODEL)");
    }

    @Test
    void cacheModesAreReflectedInConfig() {
        props.getAgent().setCache(UiProperties.CACHE_READ_ONLY);
        assertThat(generator.generate(new E2eConfigGenerator.Options("http://h", "http://h", 60_000, false)))
                .contains("cache: \"read-only\"");

        props.getAgent().setCache(UiProperties.CACHE_OFF);
        assertThat(generator.generate(new E2eConfigGenerator.Options("http://h", "http://h", 60_000, false)))
                .doesNotContain("cache:");
    }

    @Test
    void probeConfigHasNoAgent() {
        assertThat(generator.generateProbe()).doesNotContain("agents:").contains("projectId: 'venus'");
    }

    @Test
    void budgetsAreClamped() {
        assertThat(E2eConfigGenerator.budget(null)).isEqualTo(25);
        assertThat(E2eConfigGenerator.budget(0)).isEqualTo(25);
        assertThat(E2eConfigGenerator.budget(101)).isEqualTo(25);
        assertThat(E2eConfigGenerator.budget(7)).isEqualTo(7);
    }
}
