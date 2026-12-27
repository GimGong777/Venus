package io.venus.execution.service;

import io.venus.common.error.BizException;
import io.venus.common.error.ErrorCode;
import io.venus.common.util.IdUtils;
import io.venus.auth.service.ProjectAccessService;
import io.venus.system.entity.po.EnvironmentPO;
import io.venus.system.service.EnvironmentService;
import io.venus.ui.entity.po.UiCasePO;
import io.venus.ui.dto.UiCaseRequest;
import io.venus.ui.service.UiCaseService;
import io.venus.ui.entity.po.UiCaseStepPO;
import io.venus.ui.service.UiCaseStepService;
import io.venus.ui.e2e.UiCaseExecutor;
import io.venus.ui.dto.UiCaseResult;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.regex.Pattern;
import io.venus.execution.dto.UiDebugCase;
import io.venus.execution.dto.UiDebugRequest;
import io.venus.execution.dto.UiDebugResultDTO;

/**
 * UI 用例调试：在 Web 线程同步执行，复用 UiCaseExecutor，不落库。
 * reportId 传 null（调试模式：截图以 Base64 返回）。
 */
@Service
public class UiDebugService {

    /** 草稿 id 会成为工作区目录名，只允许 UUID 形态的字符。 */
    private static final Pattern SAFE_ID = Pattern.compile("^[A-Za-z0-9-]{1,36}$");

    private final ProjectAccessService access;
    private final EnvironmentService environmentService;
    private final UiCaseService uiCaseService;
    private final UiCaseStepService uiCaseStepService;
    private final UiCaseExecutor uiCaseExecutor;

    public UiDebugService(ProjectAccessService access, EnvironmentService environmentService,
                          UiCaseService uiCaseService, UiCaseStepService uiCaseStepService,
                          UiCaseExecutor uiCaseExecutor) {
        this.access = access;
        this.environmentService = environmentService;
        this.uiCaseService = uiCaseService;
        this.uiCaseStepService = uiCaseStepService;
        this.uiCaseExecutor = uiCaseExecutor;
    }

    public UiDebugResultDTO execute(String projectId, UiDebugRequest req) {
        access.requireProject(projectId);
        access.requireMember(projectId);
        boolean savedCase = notBlank(req.uiCaseId());
        UiDebugCase draft = req.draft();
        if (savedCase == (draft != null)) {
            throw new BizException(ErrorCode.INVALID_PARAM, "uiCaseId 与 case 必须二选一");
        }

        UiCasePO uiCase;
        List<UiCaseStepPO> draftSteps = null;
        if (savedCase) {
            uiCase = uiCaseService.requireInProject(projectId, req.uiCaseId());
        } else {
            UiCaseRequest caseRequest = new UiCaseRequest(draft.name(), draft.description(), draft.environmentId(),
                    draft.browser(), draft.headless(), draft.timeoutMs(), draft.caseTimeoutMs(), draft.failureStrategy(),
                    draft.agentContext(), draft.variables(), draft.steps());
            uiCase = uiCaseService.build(projectId, caseRequest);
            // 未保存的草稿沿用前端给的 id，使工作区与 AI 步骤的回放缓存可以复用
            uiCase.setId(draftId(projectId, draft.id()));
            draftSteps = uiCaseStepService.buildSteps(uiCase.getId(), draft.steps()).stream()
                    .filter(step -> Boolean.TRUE.equals(step.getEnable())).toList();
        }

        String environmentId = notBlank(req.environmentId()) ? req.environmentId() : uiCase.getEnvironmentId();
        if (!notBlank(environmentId)) {
            throw new BizException(ErrorCode.INVALID_PARAM, "请选择执行环境");
        }
        EnvironmentPO env = environmentService.requireEnabled(environmentId);

        UiCaseResult result = savedCase
                ? uiCaseExecutor.execute(uiCase, env, uiCase.getVariables(), null)
                : uiCaseExecutor.execute(uiCase, draftSteps, env, uiCase.getVariables(), null);
        return UiDebugResultDTO.of(result);
    }

    /** 草稿 id 合法且未被其它项目的用例占用时沿用，否则生成一次性 ID。 */
    private String draftId(String projectId, String requestedId) {
        if (requestedId == null || !SAFE_ID.matcher(requestedId).matches()) {
            return IdUtils.uuid();
        }
        try {
            UiCasePO existing = uiCaseService.require(requestedId);
            return projectId.equals(existing.getProjectId()) ? requestedId : IdUtils.uuid();
        } catch (BizException e) {
            // 尚未保存的新草稿
            return requestedId;
        }
    }

    private static boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }
}
