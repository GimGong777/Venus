package io.venus.auth.bootstrap;

import io.venus.auth.security.JwtProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** prod profile 的启动校验：不满足则拒绝启动。 */
@Slf4j
@Component
@Profile("prod")
@Order(1)
public class ProdStartupValidator implements ApplicationRunner {

    private final JwtProperties jwtProperties;
    private final String adminPassword;

    public ProdStartupValidator(JwtProperties jwtProperties,
                                @Value("${venus.bootstrap.admin-password:}") String adminPassword) {
        this.jwtProperties = jwtProperties;
        this.adminPassword = adminPassword;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (jwtProperties.usingDevSecret()) {
            throw new IllegalStateException("prod 环境必须通过环境变量 JWT_SECRET 配置自定义的 venus.jwt.secret（长度 ≥ 32 字节）");
        }
        if (adminPassword == null || adminPassword.isBlank()) {
            throw new IllegalStateException("prod 环境必须通过环境变量 ADMIN_PASSWORD 配置初始管理员密码");
        }
        log.info("prod 启动校验通过");
    }
}
