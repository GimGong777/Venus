package io.venus.auth.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/** 从 SecurityContext 取当前登录用户；非 Web 线程（任务执行线程）取到的是 null。 */
public final class CurrentUser {

    private CurrentUser() {
    }

    public static LoginUser get() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof LoginUser user) {
            return user;
        }
        return null;
    }

    public static String id() {
        LoginUser user = get();
        return user == null ? null : user.id();
    }

    /** 创建人字段用：没有登录上下文时记为 system。 */
    public static String idOrSystem() {
        String id = id();
        return id == null ? "system" : id;
    }

    public static boolean isSystemAdmin() {
        LoginUser user = get();
        return user != null && user.systemAdmin();
    }
}
