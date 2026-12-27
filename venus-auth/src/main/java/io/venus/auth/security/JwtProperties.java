package io.venus.auth.security;

import jakarta.annotation.PostConstruct;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.nio.charset.StandardCharsets;
import java.time.Duration;

@Data
@ConfigurationProperties(prefix = "venus.jwt")
public class JwtProperties {

    /** 开发默认密钥；prod profile 下禁止使用（见应用启动校验）。 */
    public static final String DEV_SECRET = "venus-dev-secret-change-me-32chars";

    private String secret = DEV_SECRET;

    /** Token 有效期，默认 12 小时。 */
    private Duration ttl = Duration.ofHours(12);

    @PostConstruct
    void validate() {
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("venus.jwt.secret 长度必须 >= 32 字节");
        }
        if (ttl == null || ttl.isZero() || ttl.isNegative()) {
            throw new IllegalStateException("venus.jwt.ttl 必须大于 0");
        }
    }

    /** 供启动校验判断是否仍使用开发默认密钥。 */
    public boolean usingDevSecret() {
        return DEV_SECRET.equals(secret);
    }
}
