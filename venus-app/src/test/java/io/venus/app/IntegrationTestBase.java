package io.venus.app;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * 集成测试基类：用 Testcontainers 起一个 MySQL 8.0，应用按生产方式启动（含 schema.sql 初始化与管理员初始化）。
 * 本机没有 Docker 时整类跳过，不算失败；发布前需在装有 Docker 的机器上执行。
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
abstract class IntegrationTestBase {

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36");

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) throws IOException {
        Path data = Files.createTempDirectory("venus-it");
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        // 运行时目录与截图目录放到临时目录，不落到工程里
        registry.add("venus.ui.runtime-dir", () -> data.resolve("e2e-runtime").toString());
        registry.add("venus.ui.screenshot-dir", () -> data.resolve("screenshots").toString());
    }
}
