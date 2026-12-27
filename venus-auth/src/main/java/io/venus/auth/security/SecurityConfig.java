package io.venus.auth.security;

import io.venus.common.api.Result;
import io.venus.common.error.ErrorCode;
import io.venus.common.web.JsonResponses;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import static io.venus.auth.security.JwtAuthFilter.authorities;
import static org.springframework.security.config.Customizer.withDefaults;

/** 无状态 JWT 认证：URL 层只区分系统管理员，项目权限在服务层校验。 */
@Configuration(proxyBeanMethods = false)
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public JwtAuthFilter jwtAuthFilter(JwtService jwtService) {
        return new JwtAuthFilter(jwtService);
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, JwtAuthFilter jwtAuthFilter) throws Exception {
        http.csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(a -> a
                        // 后端只提供 API（前端独立启动与部署）：公开登录、健康检查与错误页
                        .requestMatchers("/api/auth/login", "/actuator/health", "/error").permitAll()
                        // 改密码：本人可改自己的，控制器内再校验“管理员或本人”
                        .requestMatchers(HttpMethod.PUT, "/api/users/*/password").authenticated()
                        // 仅系统管理员（用户管理）
                        .requestMatchers("/api/users/**").hasRole("SYSTEM_ADMIN")
                        .anyRequest().authenticated())
                .exceptionHandling(e -> e
                        .authenticationEntryPoint((req, res, ex) ->
                                JsonResponses.write(res, 401, Result.fail(ErrorCode.UNAUTHORIZED, null)))
                        .accessDeniedHandler((req, res, ex) ->
                                JsonResponses.write(res, 403, Result.fail(ErrorCode.FORBIDDEN, null))))
                .cors(withDefaults())
                .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }
}
