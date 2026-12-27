package io.venus.system.dto;

import java.time.LocalDateTime;
import io.venus.system.entity.po.UserPO;

public record UserDTO(String id, String username, String displayName, String email,
                      Boolean systemAdmin, Boolean enable,
                      String createBy, String updateBy,
                      LocalDateTime createTime, LocalDateTime updateTime) {

    public static UserDTO of(UserPO u) {
        return new UserDTO(u.getId(), u.getUsername(), u.getDisplayName(), u.getEmail(),
                Boolean.TRUE.equals(u.getSystemAdmin()), Boolean.TRUE.equals(u.getEnable()),
                u.getCreateBy(), u.getUpdateBy(), u.getCreateTime(), u.getUpdateTime());
    }
}
