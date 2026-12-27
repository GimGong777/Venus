package io.venus.auth.bootstrap;

import io.venus.auth.spi.UserAccountPort;
import io.venus.common.error.BizException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** 首次启动时创建系统管理员；账号密码来自 venus.bootstrap.*（ADMIN_USERNAME / ADMIN_PASSWORD）。 */
@Slf4j
@Component
@Order(10)
public class AdminInitializer implements ApplicationRunner {

    static final String DEFAULT_PASSWORD = "admin123";

    private final UserAccountPort userAccountPort;
    private final String adminUsername;
    private final String adminPassword;

    public AdminInitializer(UserAccountPort userAccountPort,
                            @Value("${venus.bootstrap.admin-username:admin}") String adminUsername,
                            @Value("${venus.bootstrap.admin-password:}") String adminPassword) {
        this.userAccountPort = userAccountPort;
        this.adminUsername = adminUsername == null || adminUsername.isBlank() ? "admin" : adminUsername.trim();
        this.adminPassword = adminPassword == null || adminPassword.isBlank() ? DEFAULT_PASSWORD : adminPassword;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (userAccountPort.countSystemAdmins() > 0) {
            return;
        }
        try {
            userAccountPort.createSystemAdmin(adminUsername, adminPassword, "系统管理员");
        } catch (BizException e) {
            // 没有系统管理员、但用户名无法使用：不自动处理，避免覆盖已有账号
            log.error("系统中没有系统管理员，且无法用用户名 {} 创建（{}）。请用已有账号登录后手工指定系统管理员。",
                    adminUsername, e.getMessage());
            return;
        }
        boolean defaultPassword = DEFAULT_PASSWORD.equals(adminPassword);
        log.info("已创建初始管理员 {}。初始密码{}，请登录后立即修改。", adminUsername,
                defaultPassword ? "为默认值（未配置 ADMIN_PASSWORD）" : "来自环境变量 ADMIN_PASSWORD");
    }
}
