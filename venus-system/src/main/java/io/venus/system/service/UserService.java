package io.venus.system.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import io.venus.common.error.BizException;
import io.venus.common.error.ErrorCode;
import io.venus.auth.security.CurrentUser;
import io.venus.auth.security.LoginUser;
import io.venus.common.util.IdUtils;
import io.venus.common.util.TimeUtils;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import io.venus.system.dto.UserCreateRequest;
import io.venus.system.dto.UserDTO;
import io.venus.system.dto.UserUpdateRequest;
import io.venus.system.entity.po.UserPO;
import io.venus.system.mapper.UserMapper;

@Service
public class UserService {

    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;

    public UserService(UserMapper userMapper, PasswordEncoder passwordEncoder) {
        this.userMapper = userMapper;
        this.passwordEncoder = passwordEncoder;
    }

    /** 用户列表（不分页，用户量小），关键字匹配用户名或显示名。 */
    public List<UserDTO> list(String keyword) {
        String kw = keyword == null || keyword.isBlank() ? null : keyword.trim();
        return userMapper.selectList(Wrappers.<UserPO>lambdaQuery()
                        .and(kw != null, w -> w.like(UserPO::getUsername, kw).or().like(UserPO::getDisplayName, kw))
                        .orderByAsc(UserPO::getCreateTime))
                .stream().map(UserDTO::of).toList();
    }

    public UserDTO getDTO(String id) {
        return UserDTO.of(require(id));
    }

    /** 按 ID 取用户，不存在抛 404。 */
    public UserPO require(String id) {
        UserPO user = userMapper.selectById(id);
        if (user == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "用户不存在");
        }
        return user;
    }

    public Map<String, UserPO> mapByIds(Collection<String> ids) {
        if (ids == null || ids.isEmpty()) {
            return Map.of();
        }
        return userMapper.selectByIds(ids).stream()
                .collect(Collectors.toMap(UserPO::getId, Function.identity(), (a, b) -> a));
    }

    @Transactional
    public String create(UserCreateRequest req) {
        String username = req.username().trim();
        if (exists(username)) {
            throw new BizException(ErrorCode.CONFLICT, "用户名已存在");
        }
        LocalDateTime now = TimeUtils.now();
        UserPO user = new UserPO();
        user.setId(IdUtils.uuid());
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode(req.password()));
        user.setDisplayName(req.displayName().trim());
        user.setEmail(trimToNull(req.email()));
        user.setSystemAdmin(Boolean.TRUE.equals(req.systemAdmin()));
        user.setEnable(true);
        user.setCreateBy(CurrentUser.idOrSystem());
        user.setUpdateBy(user.getCreateBy());
        user.setCreateTime(now);
        user.setUpdateTime(now);
        userMapper.insert(user);
        return user.getId();
    }

    @Transactional
    public void update(String id, UserUpdateRequest req) {
        UserPO user = require(id);
        boolean admin = req.systemAdmin() == null ? Boolean.TRUE.equals(user.getSystemAdmin()) : req.systemAdmin();
        boolean enable = req.enable() == null ? Boolean.TRUE.equals(user.getEnable()) : req.enable();
        // 不能把最后一个启用的系统管理员降级或禁用
        if (Boolean.TRUE.equals(user.getSystemAdmin()) && Boolean.TRUE.equals(user.getEnable()) && !(admin && enable)
                && countOtherEnabledAdmins(id) == 0) {
            throw new BizException(ErrorCode.CONFLICT, "至少保留一个启用的系统管理员");
        }
        userMapper.update(null, Wrappers.<UserPO>lambdaUpdate()
                .eq(UserPO::getId, id)
                .set(UserPO::getDisplayName, req.displayName().trim())
                .set(UserPO::getEmail, trimToNull(req.email()))
                .set(UserPO::getSystemAdmin, admin)
                .set(UserPO::getEnable, enable)
                .set(UserPO::getUpdateBy, CurrentUser.idOrSystem())
                .set(UserPO::getUpdateTime, TimeUtils.now()));
    }

    /** 系统管理员可重置任何人的密码；普通用户只能改自己的。 */
    public void changePassword(String id, String newPassword) {
        require(id);
        LoginUser current = CurrentUser.get();
        boolean self = current != null && id.equals(current.id());
        if (!self && !CurrentUser.isSystemAdmin()) {
            throw new BizException(ErrorCode.FORBIDDEN, "只能修改本人的密码");
        }
        userMapper.update(null, Wrappers.<UserPO>lambdaUpdate()
                .eq(UserPO::getId, id)
                .set(UserPO::getPassword, passwordEncoder.encode(newPassword))
                .set(UserPO::getUpdateBy, CurrentUser.idOrSystem())
                .set(UserPO::getUpdateTime, TimeUtils.now()));
    }

    private boolean exists(String username) {
        Long count = userMapper.selectCount(Wrappers.<UserPO>lambdaQuery().eq(UserPO::getUsername, username));
        return count != null && count > 0;
    }

    private long countOtherEnabledAdmins(String excludeId) {
        Long count = userMapper.selectCount(Wrappers.<UserPO>lambdaQuery()
                .eq(UserPO::getSystemAdmin, true)
                .eq(UserPO::getEnable, true)
                .ne(UserPO::getId, excludeId));
        return count == null ? 0 : count;
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String v = value.trim();
        return v.isEmpty() ? null : v;
    }
}
