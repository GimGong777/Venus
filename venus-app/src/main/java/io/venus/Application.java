package io.venus;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Venus 启动类。各模块的组件都在 io.venus 下，这里统一扫描。
 */
@SpringBootApplication(scanBasePackages = "io.venus", exclude = UserDetailsServiceAutoConfiguration.class)
@ConfigurationPropertiesScan("io.venus")
@MapperScan(basePackages = "io.venus", annotationClass = org.apache.ibatis.annotations.Mapper.class)
@EnableScheduling
public class Application {

    public static void main(String[] args) {
        SpringApplication.run(Application.class, args);
    }
}
