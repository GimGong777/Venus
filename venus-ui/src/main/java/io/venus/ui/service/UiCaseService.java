package io.venus.ui.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import io.venus.common.api.PageQuery;
import io.venus.common.api.PageResult;
import io.venus.common.error.BizException;
import io.venus.common.error.ErrorCode;
import io.venus.auth.security.CurrentUser;
import io.venus.common.util.IdUtils;
import io.venus.common.util.TimeUtils;
import io.venus.auth.service.ProjectAccessService;
import io.venus.system.db.Pages;
import io.venus.system.service.EnvironmentService;
import io.venus.ui.config.UiProperties;
import io.venus.ui.e2e.E2eWorkspaces;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import io.venus.ui.dto.UiCaseDTO;
import io.venus.ui.dto.UiCaseRequest;
import io.venus.ui.dto.UiStepDTO;
import io.venus.ui.entity.po.UiCasePO;
import io.venus.ui.mapper.UiCaseMapper;

/** UI 用例 CRUD、校验与分页；删除用例时清理其 e2e 工作区。 */
@Slf4j
@Service
public class UiCaseService {

    /** e2e 的 agentContext 上限（与 venus.ui.agent.context 合计）。 */
    static final int MAX_AGENT_CONTEXT_BYTES = 16_384;
    private static final int MAX_NAME_LENGTH = 100;

    private final UiCaseMapper uiCaseMapper;
    private final UiCaseStepService uiCaseStepService;
    private final EnvironmentService environmentService;
    private final ProjectAccessService access;
    private final E2eWorkspaces workspaces;
    private final UiProperties props;

    public UiCaseService(UiCaseMapper uiCaseMapper, UiCaseStepService uiCaseStepService,
                         EnvironmentService environmentService, ProjectAccessService access,
                         E2eWorkspaces workspaces, UiProperties props) {
        this.uiCaseMapper = uiCaseMapper;
        this.uiCaseStepService = uiCaseStepService;
        this.environmentService = environmentService;
        this.access = access;
        this.workspaces = workspaces;
        this.props = props;
    }

    /** 按 update_time 倒序，keyword 模糊匹配名称；列表不带步骤。 */
    public PageResult<UiCaseDTO> page(String projectId, PageQuery page) {
        access.requireMember(projectId);
        LambdaQueryWrapper<UiCasePO> query = Wrappers.<UiCasePO>lambdaQuery()
                .eq(UiCasePO::getProjectId, projectId)
                .like(page.hasKeyword(), UiCasePO::getName, page.keyword())
                .orderByDesc(UiCasePO::getUpdateTime);
        return Pages.of(uiCaseMapper, query, page).map(c -> UiCaseDTO.of(c, List.of()));
    }

    public UiCaseDTO get(String id) {
        UiCasePO uiCase = require(id);
        access.requireMember(uiCase.getProjectId());
        return UiCaseDTO.of(uiCase, uiCaseStepService.list(id).stream().map(UiStepDTO::of).toList());
    }

    @Transactional
    public String create(String projectId, UiCaseRequest req) {
        access.requireProject(projectId);
        access.requireMember(projectId);
        UiCasePO uiCase = build(projectId, req);
        checkNameUnique(projectId, uiCase.getName(), null);
        LocalDateTime now = TimeUtils.now();
        uiCase.setId(IdUtils.uuid());
        uiCase.setProjectId(projectId);
        uiCase.setCreateBy(CurrentUser.idOrSystem());
        uiCase.setUpdateBy(uiCase.getCreateBy());
        uiCase.setCreateTime(now);
        uiCase.setUpdateTime(now);
        uiCaseMapper.insert(uiCase);
        if (req.steps() != null) {
            uiCaseStepService.replaceAll(uiCase.getId(),
                    uiCaseStepService.buildSteps(uiCase.getId(), req.steps(), knownVariables(uiCase)));
        }
        return uiCase.getId();
    }

    @Transactional
    public void update(String id, UiCaseRequest req) {
        UiCasePO existing = require(id);
        access.requireMember(existing.getProjectId());
        UiCasePO uiCase = build(existing.getProjectId(), req);
        checkNameUnique(existing.getProjectId(), uiCase.getName(), id);
        uiCase.setId(id);
        uiCase.setProjectId(existing.getProjectId());
        uiCase.setCreateBy(existing.getCreateBy());
        uiCase.setCreateTime(existing.getCreateTime());
        uiCase.setUpdateBy(CurrentUser.idOrSystem());
        uiCase.setUpdateTime(TimeUtils.now());
        uiCaseMapper.updateById(uiCase);
        // updateById 会跳过 null 字段，描述/默认环境/AI 屏面说明清空时需要显式置空
        clearNulls(id, uiCase);
        if (req.steps() != null) {
            uiCaseStepService.replaceAll(id, uiCaseStepService.buildSteps(id, req.steps(), knownVariables(uiCase)));
        }
    }

    /** 删除用例，并删除其 e2e 工作区（含回放缓存）。 */
    public void delete(String id) {
        UiCasePO uiCase = require(id);
        access.requireMember(uiCase.getProjectId());
        uiCaseMapper.deleteById(id);
        workspaces.deleteCaseWorkspace(uiCase.getProjectId(), uiCase.getId());
    }

    public UiCasePO require(String id) {
        UiCasePO uiCase = id == null ? null : uiCaseMapper.selectById(id);
        if (uiCase == null) {
            throw new BizException(ErrorCode.UI_CASE_NOT_FOUND);
        }
        return uiCase;
    }

    /** 执行引擎取用例，不存在统一返回 4002。 */
    public UiCasePO getForExecution(String id) {
        return require(id);
    }

    /** 创建执行任务时校验：用例必须属于该项目。 */
    public UiCasePO requireInProject(String projectId, String id) {
        UiCasePO uiCase = require(id);
        if (!projectId.equals(uiCase.getProjectId())) {
            throw new BizException(ErrorCode.INVALID_PARAM, "UI 用例不属于该项目: " + uiCase.getName());
        }
        return uiCase;
    }

    /** 只校验并填充字段，不落库：创建/整体保存与“未保存内容直接调试”共用。 */
    public UiCasePO build(String projectId, UiCaseRequest req) {
        if (req == null) {
            throw new BizException(ErrorCode.INVALID_PARAM, "请求内容不能为空");
        }
        String name = req.name() == null ? "" : req.name().trim();
        if (name.isEmpty()) {
            throw new BizException(ErrorCode.INVALID_PARAM, "用例名称不能为空");
        }
        if (name.length() > MAX_NAME_LENGTH) {
            throw new BizException(ErrorCode.INVALID_PARAM, "用例名称不能超过 100 个字符");
        }
        String browser = req.browser() == null || req.browser().isBlank()
                ? "chromium" : req.browser().trim().toLowerCase(Locale.ROOT);
        if (!"chromium".equals(browser)) {
            throw new BizException(ErrorCode.INVALID_PARAM, "MVP 只支持 chromium");
        }
        int timeout = req.timeoutMs() == null ? props.timeoutMs() : req.timeoutMs();
        if (timeout < UiProperties.MIN_TIMEOUT_MS || timeout > props.maxTimeoutMs()) {
            throw new BizException(ErrorCode.INVALID_PARAM,
                    "步骤默认超时必须在 1000~" + props.maxTimeoutMs() + " 毫秒之间");
        }
        int caseTimeout = req.caseTimeoutMs() == null ? props.caseTimeoutMs() : req.caseTimeoutMs();
        if (caseTimeout < UiProperties.MIN_TIMEOUT_MS || caseTimeout > props.maxCaseTimeoutMs()) {
            throw new BizException(ErrorCode.INVALID_PARAM,
                    "用例总超时必须在 1000~" + props.maxCaseTimeoutMs() + " 毫秒之间");
        }
        String strategy = req.failureStrategy() == null || req.failureStrategy().isBlank()
                ? UiCasePO.STOP : req.failureStrategy().trim().toUpperCase(Locale.ROOT);
        if (!UiCasePO.STOP.equals(strategy) && !UiCasePO.CONTINUE.equals(strategy)) {
            throw new BizException(ErrorCode.INVALID_PARAM, "失败策略只能是 STOP 或 CONTINUE");
        }
        String agentContext = trimToNull(req.agentContext());
        if (agentContext != null && agentContext.getBytes(StandardCharsets.UTF_8).length > MAX_AGENT_CONTEXT_BYTES) {
            throw new BizException(ErrorCode.INVALID_PARAM, "agentContext 不能超过 16384 字节");
        }
        String environmentId = trimToNull(req.environmentId());
        if (environmentId != null) {
            // 环境为全局资源：只校验存在，不再校验项目归属
            environmentService.require(environmentId);
        }
        Map<String, String> variables = req.variables() == null ? new LinkedHashMap<>() : req.variables();
        UiStepValidator.validateVariables(variables, props.maxVariablesBytesOr(32_768));

        UiCasePO uiCase = new UiCasePO();
        uiCase.setProjectId(projectId);
        uiCase.setName(name);
        uiCase.setDescription(trimToNull(req.description()));
        uiCase.setEnvironmentId(environmentId);
        uiCase.setBrowser(browser);
        uiCase.setHeadless(req.headless() == null || req.headless());
        uiCase.setTimeoutMs(timeout);
        uiCase.setCaseTimeoutMs(caseTimeout);
        uiCase.setFailureStrategy(strategy);
        uiCase.setAgentContext(agentContext);
        uiCase.setVariables(variables);
        return uiCase;
    }

    /** 用例变量 + 环境变量：用于步骤校验时的“AI 参数必须已定义”。 */
    public Map<String, String> knownVariables(UiCasePO uiCase) {
        Map<String, String> variables = new LinkedHashMap<>();
        if (uiCase.getEnvironmentId() != null && !uiCase.getEnvironmentId().isBlank()) {
            try {
                var env = environmentService.require(uiCase.getEnvironmentId());
                if (env.getVariables() != null) {
                    variables.putAll(env.getVariables());
                }
            } catch (BizException e) {
                log.debug("默认环境不存在，跳过环境变量: {}", uiCase.getEnvironmentId());
            }
        }
        if (uiCase.getVariables() != null) {
            variables.putAll(uiCase.getVariables());
        }
        return variables;
    }

    private void checkNameUnique(String projectId, String name, String excludeId) {
        Long count = uiCaseMapper.selectCount(Wrappers.<UiCasePO>lambdaQuery()
                .eq(UiCasePO::getProjectId, projectId)
                .eq(UiCasePO::getName, name)
                .ne(excludeId != null, UiCasePO::getId, excludeId));
        if (count != null && count > 0) {
            throw new BizException(ErrorCode.CONFLICT, "项目内已存在同名 UI 用例: " + name);
        }
    }

    private void clearNulls(String id, UiCasePO uiCase) {
        if (uiCase.getDescription() == null || uiCase.getEnvironmentId() == null || uiCase.getAgentContext() == null) {
            uiCaseMapper.update(null, Wrappers.<UiCasePO>lambdaUpdate()
                    .eq(UiCasePO::getId, id)
                    .set(uiCase.getDescription() == null, UiCasePO::getDescription, null)
                    .set(uiCase.getEnvironmentId() == null, UiCasePO::getEnvironmentId, null)
                    .set(uiCase.getAgentContext() == null, UiCasePO::getAgentContext, null));
        }
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String v = value.trim();
        return v.isEmpty() ? null : v;
    }
}
