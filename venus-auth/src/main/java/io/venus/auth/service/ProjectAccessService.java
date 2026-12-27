package io.venus.auth.service;

import io.venus.auth.spi.ProjectAccessPort;
import io.venus.common.error.BizException;
import io.venus.common.error.ErrorCode;
import org.springframework.stereotype.Service;

/**
 * 项目访问校验：项目已与成员解耦，不再维护项目成员/项目角色。
 * 所有登录用户均可访问项目内资源（登录由 SecurityConfig 过滤链保证），这里只校验项目存在。
 */
@Service
public class ProjectAccessService {

    private final ProjectAccessPort projectAccessPort;

    public ProjectAccessService(ProjectAccessPort projectAccessPort) {
        this.projectAccessPort = projectAccessPort;
    }

    /** 项目必须存在（已删除视为不存在），否则 404。 */
    public void requireProject(String projectId) {
        if (projectId == null || !projectAccessPort.exists(projectId)) {
            throw new BizException(ErrorCode.NOT_FOUND, "项目不存在");
        }
    }

    /** 项目内资源（接口/场景/UI 用例/环境/报告）读写：仅校验项目存在。 */
    public void requireMember(String projectId) {
        requireProject(projectId);
    }

    /** 项目设置、环境管理、调试与执行：仅校验项目存在。 */
    public void requireAdmin(String projectId) {
        requireProject(projectId);
    }
}
