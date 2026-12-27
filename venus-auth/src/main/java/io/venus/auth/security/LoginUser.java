package io.venus.auth.security;

/** 登录用户：JWT 里的身份信息，放入 SecurityContext 的 principal。 */
public record LoginUser(String id, String username, boolean systemAdmin) {
}
