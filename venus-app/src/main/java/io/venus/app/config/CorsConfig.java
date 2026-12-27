package io.venus.app.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * 前后端各自启动：前端是独立工程（开发时 localhost:5173，预览 4173），接口一律跨域访问，
 * 所以所有 profile 都开放 CORS。允许的来源用 venus.cors.allowed-origins 配置（逗号分隔，支持通配）。
 */
@Configuration(proxyBeanMethods = false)
public class CorsConfig {

    @Bean
    public UrlBasedCorsConfigurationSource corsConfigurationSource(
            @Value("${venus.cors.allowed-origins:http://localhost:5173,http://127.0.0.1:5173,"
                    + "http://localhost:4173,http://127.0.0.1:4173}") String allowedOrigins) {
        CorsConfiguration config = new CorsConfiguration();
        // 用 originPatterns：既支持精确来源，也支持 http://192.168.*:* 这类内网地址
        config.setAllowedOriginPatterns(origins(allowedOrigins));
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));
        // 用 Bearer Token 而不是 Cookie，不开启 credentials
        config.setAllowCredentials(false);
        config.setMaxAge(3600L);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", config);
        return source;
    }

    static List<String> origins(String allowedOrigins) {
        List<String> origins = new ArrayList<>();
        if (allowedOrigins == null) {
            return origins;
        }
        Arrays.stream(allowedOrigins.split(","))
                .map(String::trim)
                .filter(value -> !value.isEmpty())
                .forEach(origins::add);
        return origins;
    }
}
