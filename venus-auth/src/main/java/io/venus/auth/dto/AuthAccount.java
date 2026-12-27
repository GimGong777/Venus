package io.venus.auth.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;

import java.time.LocalDateTime;

/**
 * 认证用的账号视图（登录响应、/me 使用）。
 * 字段与用户管理接口的 UserDTO 一致，前端可以用同一份类型；
 * 认证模块不依赖用户管理所在的 venus-system，数据经 {@link io.venus.auth.spi.UserAccountPort} 获取。
 */
public record AuthAccount(String id, String username,
                          /** BCrypt 密文：只供内部校验，绝不出现在 JSON 里。 */
                          @JsonIgnore String passwordHash,
                          String displayName, String email,
                          Boolean systemAdmin, Boolean enable,
                          String createBy, String updateBy,
                          LocalDateTime createTime, LocalDateTime updateTime) {

    /** 输出给前端的视图：不含密码哈希。 */
    public AuthAccount withoutPassword() {
        return new AuthAccount(id, username, null, displayName, email, systemAdmin, enable,
                createBy, updateBy, createTime, updateTime);
    }
}
