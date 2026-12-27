package io.venus.auth.spi;

import io.venus.auth.dto.AuthAccount;

import java.util.Optional;

/**
 * 认证所需的用户数据端口（由 venus-system 实现）。
 * 认证模块只依赖这个接口，避免 auth ⇄ system 的循环依赖。
 */
public interface UserAccountPort {

    /** 按登录名查账号（含密码哈希）。 */
    Optional<AuthAccount> findByUsername(String username);

    /** 按 ID 查账号（含密码哈希）。 */
    Optional<AuthAccount> findById(String id);

    /** 系统中启用的系统管理员数量。 */
    long countSystemAdmins();

    /** 创建系统管理员并返回 ID；用户名已存在时抛 CONFLICT。 */
    String createSystemAdmin(String username, String rawPassword, String displayName);
}
