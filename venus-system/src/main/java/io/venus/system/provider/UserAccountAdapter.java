package io.venus.system.provider;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import io.venus.auth.dto.AuthAccount;
import io.venus.auth.spi.UserAccountPort;
import org.springframework.stereotype.Component;

import java.util.Optional;
import io.venus.system.dto.UserCreateRequest;
import io.venus.system.entity.po.UserPO;
import io.venus.system.mapper.UserMapper;
import io.venus.system.service.UserService;

/** 认证所需用户数据的适配器：把系统的 t_sys_user 提供给 venus-auth。 */
@Component
public class UserAccountAdapter implements UserAccountPort {

    private final UserMapper userMapper;
    private final UserService userService;

    public UserAccountAdapter(UserMapper userMapper, UserService userService) {
        this.userMapper = userMapper;
        this.userService = userService;
    }

    @Override
    public Optional<AuthAccount> findByUsername(String username) {
        return Optional.ofNullable(userMapper.selectOne(
                        Wrappers.<UserPO>lambdaQuery().eq(UserPO::getUsername, username)))
                .map(UserAccountAdapter::toAccount);
    }

    @Override
    public Optional<AuthAccount> findById(String id) {
        return Optional.ofNullable(id == null ? null : userMapper.selectById(id))
                .map(UserAccountAdapter::toAccount);
    }

    @Override
    public long countSystemAdmins() {
        Long count = userMapper.selectCount(Wrappers.<UserPO>lambdaQuery().eq(UserPO::getSystemAdmin, true));
        return count == null ? 0 : count;
    }

    @Override
    public String createSystemAdmin(String username, String rawPassword, String displayName) {
        return userService.create(new UserCreateRequest(username, rawPassword, displayName, null, true));
    }

    static AuthAccount toAccount(UserPO user) {
        return new AuthAccount(user.getId(), user.getUsername(), user.getPassword(), user.getDisplayName(),
                user.getEmail(), Boolean.TRUE.equals(user.getSystemAdmin()), Boolean.TRUE.equals(user.getEnable()),
                user.getCreateBy(), user.getUpdateBy(), user.getCreateTime(), user.getUpdateTime());
    }
}
