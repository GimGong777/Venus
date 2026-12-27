package io.venus.system.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import io.venus.auth.security.CurrentUser;
import io.venus.auth.service.ProjectAccessService;
import io.venus.common.util.IdUtils;
import io.venus.common.util.TimeUtils;
import io.venus.system.dto.ProjectDTO;
import io.venus.system.dto.ProjectRequest;
import io.venus.system.entity.po.ProjectPO;
import io.venus.system.mapper.ProjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/** 项目：已与成员解耦，所有登录用户可查看和管理全部项目。 */
@Service
public class ProjectService {

    private final ProjectMapper projectMapper;
    private final ProjectAccessService access;

    public ProjectService(ProjectMapper projectMapper, ProjectAccessService access) {
        this.projectMapper = projectMapper;
        this.access = access;
    }

    /** 项目列表：所有登录用户看到全部项目，按创建时间倒序。 */
    public List<ProjectDTO> list() {
        LambdaQueryWrapper<ProjectPO> query = Wrappers.<ProjectPO>lambdaQuery()
                .orderByDesc(ProjectPO::getCreateTime);
        return projectMapper.selectList(query).stream().map(ProjectDTO::of).toList();
    }

    @Transactional
    public String create(ProjectRequest req) {
        LocalDateTime now = TimeUtils.now();
        ProjectPO project = new ProjectPO();
        project.setId(IdUtils.uuid());
        project.setName(req.name().trim());
        project.setDescription(trimToNull(req.description()));
        project.setEnable(req.enable() == null || req.enable());
        project.setCreateBy(CurrentUser.idOrSystem());
        project.setUpdateBy(project.getCreateBy());
        project.setCreateTime(now);
        project.setUpdateTime(now);
        projectMapper.insert(project);
        return project.getId();
    }

    public ProjectDTO get(String id) {
        access.requireProject(id);
        return ProjectDTO.of(projectMapper.selectById(id));
    }

    public void update(String id, ProjectRequest req) {
        access.requireProject(id);
        projectMapper.update(null, Wrappers.<ProjectPO>lambdaUpdate()
                .eq(ProjectPO::getId, id)
                .set(ProjectPO::getName, req.name().trim())
                .set(ProjectPO::getDescription, trimToNull(req.description()))
                .set(req.enable() != null, ProjectPO::getEnable, req.enable())
                .set(ProjectPO::getUpdateBy, CurrentUser.idOrSystem())
                .set(ProjectPO::getUpdateTime, TimeUtils.now()));
    }

    /** 删除项目；MVP 不级联删除项目下的接口/场景/UI 用例。 */
    public void delete(String id) {
        access.requireProject(id);
        projectMapper.deleteById(id);
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String v = value.trim();
        return v.isEmpty() ? null : v;
    }
}
