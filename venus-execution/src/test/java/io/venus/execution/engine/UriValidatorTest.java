package io.venus.execution.engine;

import io.venus.common.error.BizException;
import org.junit.jupiter.api.Test;

import java.net.InetAddress;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class UriValidatorTest {

    private final UriValidator open = new UriValidator(false);
    private final UriValidator strict = new UriValidator(true);

    @Test
    void acceptsHttpAndHttps() {
        assertThat(open.toHttpUri("http://example.com/api").toString()).isEqualTo("http://example.com/api");
        assertThat(open.toHttpUri("https://example.com:8443/api?x=1").getHost()).isEqualTo("example.com");
    }

    @Test
    void rejectsNonHttpSchemes() {
        assertThatThrownBy(() -> open.toHttpUri("ftp://example.com/a")).isInstanceOf(BizException.class)
                .hasMessageContaining("仅支持 http/https");
        assertThatThrownBy(() -> open.toHttpUri("file:///etc/passwd")).isInstanceOf(BizException.class);
        assertThatThrownBy(() -> open.toHttpUri("javascript:alert(1)")).isInstanceOf(BizException.class);
    }

    @Test
    void rejectsAddressWithoutHostOrScheme() {
        assertThatThrownBy(() -> open.toHttpUri("/relative/path")).isInstanceOf(BizException.class);
        assertThatThrownBy(() -> open.toHttpUri("http:///no-host")).isInstanceOf(BizException.class)
                .hasMessageContaining("缺少主机名");
    }

    @Test
    void escapesSpacesAndNonAsciiCharacters() {
        String url = open.toHttpUri("http://example.com/a b/中文?x=1").toString();

        assertThat(url).isEqualTo("http://example.com/a%20b/%E4%B8%AD%E6%96%87?x=1");
    }

    @Test
    void keepsAlreadyEncodedUrl() {
        assertThat(open.toHttpUri("http://example.com/a%20b?x=%E4%B8%AD").toString())
                .isEqualTo("http://example.com/a%20b?x=%E4%B8%AD");
    }

    @Test
    void privateAndLoopbackAddressesBlockedWhenEnabled() {
        for (String host : new String[]{"127.0.0.1", "localhost", "10.0.0.1", "192.168.1.1", "169.254.1.1", "0.0.0.0"}) {
            assertThatThrownBy(() -> strict.toHttpUri("http://" + host + "/x"))
                    .as(host)
                    .isInstanceOf(BizException.class)
                    .hasMessageContaining("已被阻断");
        }
    }

    @Test
    void loopbackAllowedWhenBlockingDisabled() {
        assertThat(open.toHttpUri("http://127.0.0.1:8080/x").getHost()).isEqualTo("127.0.0.1");
    }

    @Test
    void isBlockedClassifiesAddresses() throws Exception {
        assertThat(UriValidator.isBlocked(InetAddress.getByName("127.0.0.1"))).isTrue();
        assertThat(UriValidator.isBlocked(InetAddress.getByName("::1"))).isTrue();
        assertThat(UriValidator.isBlocked(InetAddress.getByName("10.1.2.3"))).isTrue();
        assertThat(UriValidator.isBlocked(InetAddress.getByName("172.16.0.1"))).isTrue();
        assertThat(UriValidator.isBlocked(InetAddress.getByName("192.168.0.1"))).isTrue();
        assertThat(UriValidator.isBlocked(InetAddress.getByName("169.254.0.1"))).isTrue();
        assertThat(UriValidator.isBlocked(InetAddress.getByName("8.8.8.8"))).isFalse();
    }
}
