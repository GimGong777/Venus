package io.venus.system.dto;

import java.time.LocalDateTime;
import io.venus.system.entity.po.ProjectPO;

public record ProjectDTO(String id, String name, String description, Boolean enable,
                         String createBy, String updateBy, LocalDateTime createTime, LocalDateTime updateTime) {

    public static ProjectDTO of(ProjectPO p) {
        return new ProjectDTO(p.getId(), p.getName(), p.getDescription(),
                Boolean.TRUE.equals(p.getEnable()), p.getCreateBy(), p.getUpdateBy(), p.getCreateTime(), p.getUpdateTime());
    }
}
