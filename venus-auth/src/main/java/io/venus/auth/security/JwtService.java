package io.venus.auth.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;

/** JWT 签发与解析（HS256）。Claims：sub=userId、username、sysAdmin、iat、exp。 */
@Component
public class JwtService {

    private final JwtProperties properties;
    private final SecretKey key;

    public JwtService(JwtProperties properties) {
        this.properties = properties;
        this.key = Keys.hmacShaKeyFor(properties.getSecret().getBytes(StandardCharsets.UTF_8));
    }

    public String issue(LoginUser user) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(user.id())
                .claim("username", user.username())
                .claim("sysAdmin", user.systemAdmin())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(properties.getTtl())))
                .signWith(key, Jwts.SIG.HS256)
                .compact();
    }

    /** 过期或被篡改时抛出 JwtException。 */
    public LoginUser parse(String token) {
        Claims claims = Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
        return new LoginUser(claims.getSubject(), claims.get("username", String.class),
                Boolean.TRUE.equals(claims.get("sysAdmin", Boolean.class)));
    }

    /** 与 Token 中 exp 一致的过期时间（JWT 精确到秒）。 */
    public Instant expiresAt() {
        return Instant.now().plus(properties.getTtl()).truncatedTo(ChronoUnit.SECONDS);
    }
}
