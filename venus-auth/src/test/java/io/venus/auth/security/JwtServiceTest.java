package io.venus.auth.security;

import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private static final String SECRET = "unit-test-secret-0123456789abcdef0123456789";

    private JwtService serviceWithTtl(Duration ttl) {
        JwtProperties properties = new JwtProperties();
        properties.setSecret(SECRET);
        properties.setTtl(ttl);
        return new JwtService(properties);
    }

    @Test
    void issueThenParseRoundTrips() {
        JwtService service = serviceWithTtl(Duration.ofHours(1));

        String token = service.issue(new LoginUser("u1", "alice", true));
        LoginUser parsed = service.parse(token);

        assertThat(parsed.id()).isEqualTo("u1");
        assertThat(parsed.username()).isEqualTo("alice");
        assertThat(parsed.systemAdmin()).isTrue();
    }

    @Test
    void nonAdminKeepsFlagFalse() {
        JwtService service = serviceWithTtl(Duration.ofHours(1));

        assertThat(service.parse(service.issue(new LoginUser("u2", "bob", false))).systemAdmin()).isFalse();
    }

    @Test
    void tamperedTokenIsRejected() {
        JwtService service = serviceWithTtl(Duration.ofHours(1));
        String token = service.issue(new LoginUser("u1", "alice", true));
        String tampered = token.substring(0, token.length() - 2) + "xx";

        assertThatThrownBy(() -> service.parse(tampered)).isInstanceOf(JwtException.class);
    }

    @Test
    void tokenSignedWithAnotherSecretIsRejected() {
        String token = serviceWithTtl(Duration.ofHours(1)).issue(new LoginUser("u1", "alice", true));

        JwtProperties other = new JwtProperties();
        other.setSecret("another-secret-that-is-long-enough-0123456789");
        other.setTtl(Duration.ofHours(1));
        assertThatThrownBy(() -> new JwtService(other).parse(token)).isInstanceOf(JwtException.class);
    }

    @Test
    void expiredTokenIsRejected() {
        JwtService service = serviceWithTtl(Duration.ofSeconds(-5));
        String token = service.issue(new LoginUser("u1", "alice", true));

        assertThatThrownBy(() -> service.parse(token)).isInstanceOf(JwtException.class);
    }

    @Test
    void expiresAtIsInTheFutureWithSecondPrecision() {
        JwtService service = serviceWithTtl(Duration.ofHours(1));

        assertThat(service.expiresAt()).isAfter(Instant.now());
        assertThat(service.expiresAt().getNano()).isZero();
    }

    @Test
    void propertiesRejectShortSecret() {
        JwtProperties properties = new JwtProperties();
        properties.setSecret("too-short");

        assertThatThrownBy(properties::validate).isInstanceOf(IllegalStateException.class);
    }
}
