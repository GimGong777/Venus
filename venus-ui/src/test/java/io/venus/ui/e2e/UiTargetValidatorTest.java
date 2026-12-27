package io.venus.ui.e2e;

import io.venus.common.error.BizException;
import io.venus.common.error.ErrorCode;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class UiTargetValidatorTest {

    @Test
    void loopbackHttpIsUsedDirectly() {
        UiTargetValidator.Target target = UiTargetValidator.validate("http://127.0.0.1:18080/", true);

        assertThat(target.loopback()).isTrue();
        assertThat(target.needsForward()).isFalse();
        assertThat(target.url()).isEqualTo("http://127.0.0.1:18080");
        assertThat(target.port()).isEqualTo(18080);
    }

    @Test
    void nonLoopbackHttpNeedsForward() {
        UiTargetValidator.Target target = UiTargetValidator.validate("http://10.0.0.5:8080/app/", true);

        assertThat(target.loopback()).isFalse();
        assertThat(target.needsForward()).isTrue();
        assertThat(target.url()).isEqualTo("http://10.0.0.5:8080/app");
    }

    @Test
    void nonLoopbackHttpWithoutForwardIsRejected() {
        assertThatThrownBy(() -> UiTargetValidator.validate("http://10.0.0.5:8080", false))
                .isInstanceOf(BizException.class)
                .extracting(e -> ((BizException) e).errorCode())
                .isEqualTo(ErrorCode.UI_TARGET_NOT_ALLOWED);
    }

    @Test
    void httpsAnywhereIsAccepted() {
        UiTargetValidator.Target target = UiTargetValidator.validate("https://demo.example.com/app", false);

        assertThat(target.loopback()).isFalse();
        assertThat(target.needsForward()).isFalse();
        assertThat(target.port()).isEqualTo(443);
    }

    @Test
    void rejectsNonHttpSchemesAndBadUrls() {
        for (String url : new String[]{"ftp://h/a", "file:///c:/x", "javascript:alert(1)", "http:///nohost", "", null}) {
            assertThatThrownBy(() -> UiTargetValidator.validate(url, true)).as(String.valueOf(url))
                    .isInstanceOf(BizException.class);
        }
    }

    @Test
    void rejectsQueryFragmentAndUserInfo() {
        assertThatThrownBy(() -> UiTargetValidator.validate("http://127.0.0.1:1/a?x=1", true))
                .isInstanceOf(BizException.class).hasMessageContaining("查询参数");
        assertThatThrownBy(() -> UiTargetValidator.validate("http://user:pw@127.0.0.1:1/", true))
                .isInstanceOf(BizException.class).hasMessageContaining("用户名");
    }

    @Test
    void loopbackHostDetectionMatchesE2e() {
        for (String host : new String[]{"localhost", "LOCALHOST", "app.localhost", "127.0.0.1", "127.1.2.3", "::1"}) {
            assertThat(UiTargetValidator.isLoopbackHost(host)).as(host).isTrue();
        }
        for (String host : new String[]{"10.0.0.1", "example.com", "localhost.example.com", "128.0.0.1"}) {
            assertThat(UiTargetValidator.isLoopbackHost(host)).as(host).isFalse();
        }
    }

    @Test
    void navigationUrlRules() {
        Map<String, String> vars = Map.of("baseUrl", "http://127.0.0.1:18080");
        UiTargetValidator.checkNavigationUrl("{{baseUrl}}/login", vars);
        UiTargetValidator.checkNavigationUrl("/login", vars);
        UiTargetValidator.checkNavigationUrl("https://a.example.com/x", vars);

        assertThatThrownBy(() -> UiTargetValidator.checkNavigationUrl("javascript:alert(1)", vars))
                .isInstanceOf(BizException.class);
        assertThatThrownBy(() -> UiTargetValidator.checkNavigationUrl(" ja\nvascript:alert(1)", vars))
                .isInstanceOf(BizException.class);
        assertThatThrownBy(() -> UiTargetValidator.checkNavigationUrl("login", vars))
                .isInstanceOf(BizException.class);
        assertThatThrownBy(() -> UiTargetValidator.checkNavigationUrl(null, vars))
                .isInstanceOf(BizException.class);
    }

    @Test
    void undefinedVariablesAreTreatedAsUnknownButKeepStructure() {
        // {{baseUrl}} 未知时替换为空串，整体仍是相对路径
        UiTargetValidator.checkNavigationUrl("{{baseUrl}}/login", Map.of());
        // 协议由变量决定时无法在保存期确认是 http/https，按设计拒绝（避免经变量注入 javascript: 等协议）
        assertThatThrownBy(() -> UiTargetValidator.checkNavigationUrl("{{scheme}}://h/a", Map.of()))
                .isInstanceOf(BizException.class);
    }

    @Test
    void referencedVariablesAreCollectedInOrder() {
        assertThat(UiTargetValidator.referencedVariables("{{a}}/{{b}}/{{a}}")).containsExactly("a", "b");
        assertThat(UiTargetValidator.referencedVariables(null)).isEmpty();
    }
}
