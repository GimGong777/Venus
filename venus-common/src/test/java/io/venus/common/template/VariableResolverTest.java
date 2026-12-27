package io.venus.common.template;

import io.venus.common.error.BizException;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class VariableResolverTest {

    @Test
    void replacesPlaceholdersFromEnvironment() {
        VariableContext ctx = new VariableContext();
        ctx.putEnv(Map.of("host", "https://api.example.com", "token", "abc"));

        assertThat(VariableResolver.resolve("{{host}}/users?token={{token}}", ctx))
                .isEqualTo("https://api.example.com/users?token=abc");
    }

    @Test
    void textWithoutPlaceholdersIsReturnedUnchanged() {
        assertThat(VariableResolver.resolve("plain text", new VariableContext())).isEqualTo("plain text");
        assertThat(VariableResolver.resolve(null, new VariableContext())).isNull();
    }

    @Test
    void higherPriorityScopeWins() {
        VariableContext ctx = new VariableContext();
        ctx.putEnv(Map.of("v", "env"));
        assertThat(VariableResolver.resolve("{{v}}", ctx)).isEqualTo("env");

        ctx.putScenario(Map.of("v", "scenario"));
        assertThat(VariableResolver.resolve("{{v}}", ctx)).isEqualTo("scenario");

        ctx.putStep(Map.of("v", "step"));
        assertThat(VariableResolver.resolve("{{v}}", ctx)).isEqualTo("step");

        ctx.putExtracted("v", "extracted");
        assertThat(VariableResolver.resolve("{{v}}", ctx)).isEqualTo("extracted");
    }

    @Test
    void stepVariablesAreReplacedAsAWhole() {
        VariableContext ctx = new VariableContext();
        ctx.putStep(Map.of("a", "1", "b", "2"));
        ctx.putStep(Map.of("a", "3"));

        assertThat(VariableResolver.resolve("{{a}}", ctx)).isEqualTo("3");
        assertThat(ctx.get("b")).as("上一步的步骤变量不应泄漏到下一步").isNull();
    }

    @Test
    void undefinedVariableThrows() {
        assertThatThrownBy(() -> VariableResolver.resolve("{{nope}}", new VariableContext()))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("变量未定义: nope");
    }

    @Test
    void builtinVariables() {
        VariableContext ctx = new VariableContext();

        assertThat(VariableResolver.resolve("{{$timestamp}}", ctx)).matches("\\d{13}");
        String uuid = VariableResolver.resolve("{{$uuid}}", ctx);
        assertThat(uuid).hasSize(36);
        assertThat(UUID.fromString(uuid).toString()).isEqualTo(uuid);
        assertThat(VariableResolver.resolve("{{$randomInt}}", ctx)).matches("\\d{1,6}");
    }

    @Test
    void collectsReferencedNamesInOrder() {
        assertThat(VariableResolver.names("{{a}} {{b}} {{ a }}{{c}}")).containsExactly("a", "b", "c");
        assertThat(VariableResolver.names(null)).isEmpty();
    }
}
