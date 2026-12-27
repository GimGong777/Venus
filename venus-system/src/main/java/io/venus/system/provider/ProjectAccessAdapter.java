package io.venus.system.provider;

import io.venus.auth.spi.ProjectAccessPort;
import io.venus.system.mapper.ProjectMapper;
import org.springframework.stereotype.Component;

/** 项目访问校验的数据适配器：只提供项目存在性（项目已与成员解耦）。 */
@Component
public class ProjectAccessAdapter implements ProjectAccessPort {

    private final ProjectMapper projectMapper;

    public ProjectAccessAdapter(ProjectMapper projectMapper) {
        this.projectMapper = projectMapper;
    }

    @Override
    public boolean exists(String projectId) {
        return projectId != null && projectMapper.selectById(projectId) != null;
    }
}
