package io.venus.ui.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import io.venus.auth.security.CurrentUser;
import io.venus.common.error.BizException;
import io.venus.common.error.ErrorCode;
import io.venus.common.util.IdUtils;
import io.venus.common.util.TimeUtils;
import io.venus.auth.service.ProjectAccessService;
import io.venus.system.entity.po.EnvironmentPO;
import io.venus.system.mapper.EnvironmentMapper;
import io.venus.ui.config.UiProperties;
import io.venus.ui.dto.UiStepDef;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import io.venus.ui.entity.po.UiCasePO;
import io.venus.ui.entity.po.UiCaseStepPO;
import io.venus.ui.mapper.UiCaseMapper;
import io.venus.ui.mapper.UiCaseStepMapper;

/** UI 步骤的增删改与排序；sort 由服务端维护，新增追加到末尾，删除后重新连续编号。 */
@Service
public class UiCaseStepService {

    private final UiCaseStepMapper uiCaseStepMapper;
    private final UiCaseMapper uiCaseMapper;
    private final EnvironmentMapper environmentMapper;
    private final ProjectAccessService access;
    private final UiProperties props;

    public UiCaseStepService(UiCaseStepMapper uiCaseStepMapper, UiCaseMapper uiCaseMapper,
                             EnvironmentMapper environmentMapper, ProjectAccessService access, UiProperties props) {
        this.uiCaseStepMapper = uiCaseStepMapper;
        this.uiCaseMapper = uiCaseMapper;
        this.environmentMapper = environmentMapper;
        this.access = access;
        this.props = props;
    }

    /** 执行引擎用：启用的步骤，按 sort 升序。 */
    public List<UiCaseStepPO> listEnabled(String caseId) {
        return uiCaseStepMapper.selectList(Wrappers.<UiCaseStepPO>lambdaQuery()
                .eq(UiCaseStepPO::getCaseId, caseId)
                .eq(UiCaseStepPO::getEnable, true)
                .orderByAsc(UiCaseStepPO::getSort));
    }

    public List<UiCaseStepPO> list(String caseId) {
        return uiCaseStepMapper.selectList(Wrappers.<UiCaseStepPO>lambdaQuery()
                .eq(UiCaseStepPO::getCaseId, caseId).orderByAsc(UiCaseStepPO::getSort));
    }

    @Transactional
    public String add(String caseId, UiStepDef def) {
        UiCasePO uiCase = requireCase(caseId);
        Long count = uiCaseStepMapper.selectCount(
                Wrappers.<UiCaseStepPO>lambdaQuery().eq(UiCaseStepPO::getCaseId, caseId));
        int sort = (int) (count == null ? 0 : count) + 1;
        UiCaseStepPO step = buildOne(caseId, sort, def, contextFor(uiCase));
        uiCaseStepMapper.insert(step);
        return step.getId();
    }

    /** 更新步骤内容；保留 ID、sort、createBy、createTime，刷新 updateBy、updateTime。 */
    @Transactional
    public void update(String caseId, String stepId, UiStepDef def) {
        UiCasePO uiCase = requireCase(caseId);
        UiCaseStepPO existing = requireStep(caseId, stepId);
        UiCaseStepPO step = buildOne(caseId, existing.getSort(), def, contextFor(uiCase));
        step.setId(existing.getId());
        step.setCreateBy(existing.getCreateBy());
        step.setCreateTime(existing.getCreateTime());
        step.setUpdateBy(CurrentUser.idOrSystem());
        step.setUpdateTime(TimeUtils.now());
        uiCaseStepMapper.updateById(step);
    }

    @Transactional
    public void delete(String caseId, String stepId) {
        requireCase(caseId);
        requireStep(caseId, stepId);
        uiCaseStepMapper.deleteById(stepId);
        renumber(caseId);
    }

    /** 整体重排：stepIds 必须与用例现有步骤一一对应。 */
    @Transactional
    public void reorder(String caseId, List<String> stepIds) {
        requireCase(caseId);
        List<UiCaseStepPO> steps = list(caseId);
        Map<String, UiCaseStepPO> byId = new LinkedHashMap<>();
        for (UiCaseStepPO step : steps) {
            byId.put(step.getId(), step);
        }
        Set<String> given = stepIds == null ? Set.of() : new HashSet<>(stepIds);
        if (stepIds == null || stepIds.size() != steps.size() || given.size() != stepIds.size()
                || !given.equals(byId.keySet())) {
            throw new BizException(ErrorCode.INVALID_PARAM, "stepIds 必须与用例现有步骤一一对应");
        }
        for (int i = 0; i < stepIds.size(); i++) {
            UiCaseStepPO step = byId.get(stepIds.get(i));
            if (!Integer.valueOf(i + 1).equals(step.getSort())) {
                uiCaseStepMapper.update(null, Wrappers.<UiCaseStepPO>lambdaUpdate()
                        .eq(UiCaseStepPO::getId, step.getId()).set(UiCaseStepPO::getSort, i + 1)
                        .set(UiCaseStepPO::getUpdateBy, CurrentUser.idOrSystem())
                        .set(UiCaseStepPO::getUpdateTime, TimeUtils.now()));
            }
        }
    }

    /**
     * 校验并构造步骤（不落库）：UI 调试未保存的草稿用。
     * 不知道用例变量时跳过“AI 参数必须已定义”的检查。
     */
    public List<UiCaseStepPO> buildSteps(String caseId, List<UiStepDef> steps) {
        return buildSteps(caseId, steps, null);
    }

    public List<UiCaseStepPO> buildSteps(String caseId, List<UiStepDef> steps, Map<String, String> variables) {
        if (steps == null) {
            return List.of();
        }
        int max = props.maxStepsPerCaseOr(100);
        if (steps.size() > max) {
            throw new BizException(ErrorCode.INVALID_PARAM, "单个 UI 用例最多 " + max + " 个步骤");
        }
        UiStepValidator.Context ctx = new UiStepValidator.Context(variables, props.getAgent().isEnabled(),
                props.timeoutMs(), props.maxTimeoutMs());
        List<UiCaseStepPO> result = new ArrayList<>(steps.size());
        for (int i = 0; i < steps.size(); i++) {
            result.add(buildOne(caseId, i + 1, steps.get(i), ctx));
        }
        return result;
    }

    /** 整体保存：先删后插（用例创建/更新携带 steps 时）。 */
    @Transactional
    public void replaceAll(String caseId, List<UiCaseStepPO> steps) {
        uiCaseStepMapper.delete(Wrappers.<UiCaseStepPO>lambdaQuery().eq(UiCaseStepPO::getCaseId, caseId));
        for (UiCaseStepPO step : steps) {
            uiCaseStepMapper.insert(step);
        }
    }

    private UiCaseStepPO buildOne(String caseId, int sort, UiStepDef def, UiStepValidator.Context ctx) {
        UiStepValidator.Normalized n = UiStepValidator.validate(def, sort, ctx);
        LocalDateTime now = TimeUtils.now();
        String operator = CurrentUser.idOrSystem();
        UiCaseStepPO step = new UiCaseStepPO();
        step.setId(IdUtils.uuid());
        step.setCaseId(caseId);
        step.setSort(sort);
        step.setName(n.name());
        step.setAction(n.action().name());
        step.setLocatorType(n.locatorType());
        step.setLocatorValue(n.locatorValue());
        step.setInputValue(n.inputValue());
        step.setTimeoutMs(n.timeoutMs());
        step.setScreenshot(n.screenshot());
        step.setEnable(n.enable());
        step.setCreateBy(operator);
        step.setUpdateBy(operator);
        step.setCreateTime(now);
        step.setUpdateTime(now);
        return step;
    }

    /** 校验上下文里的已知变量：环境变量（有默认环境时）+ 用例变量。 */
    private UiStepValidator.Context contextFor(UiCasePO uiCase) {
        Map<String, String> variables = new LinkedHashMap<>();
        if (uiCase.getEnvironmentId() != null && !uiCase.getEnvironmentId().isBlank()) {
            EnvironmentPO env = environmentMapper.selectById(uiCase.getEnvironmentId());
            if (env != null && env.getVariables() != null) {
                variables.putAll(env.getVariables());
            }
        }
        if (uiCase.getVariables() != null) {
            variables.putAll(uiCase.getVariables());
        }
        return new UiStepValidator.Context(variables, props.getAgent().isEnabled(),
                props.timeoutMs(), props.maxTimeoutMs());
    }

    private UiCasePO requireCase(String caseId) {
        UiCasePO uiCase = caseId == null ? null : uiCaseMapper.selectById(caseId);
        if (uiCase == null) {
            throw new BizException(ErrorCode.UI_CASE_NOT_FOUND);
        }
        access.requireMember(uiCase.getProjectId());
        return uiCase;
    }

    private UiCaseStepPO requireStep(String caseId, String stepId) {
        UiCaseStepPO step = stepId == null ? null : uiCaseStepMapper.selectById(stepId);
        if (step == null || !caseId.equals(step.getCaseId())) {
            throw new BizException(ErrorCode.NOT_FOUND, "步骤不存在");
        }
        return step;
    }

    private void renumber(String caseId) {
        List<UiCaseStepPO> steps = list(caseId);
        for (int i = 0; i < steps.size(); i++) {
            UiCaseStepPO step = steps.get(i);
            if (!Integer.valueOf(i + 1).equals(step.getSort())) {
                uiCaseStepMapper.update(null, Wrappers.<UiCaseStepPO>lambdaUpdate()
                        .eq(UiCaseStepPO::getId, step.getId()).set(UiCaseStepPO::getSort, i + 1)
                        .set(UiCaseStepPO::getUpdateBy, CurrentUser.idOrSystem())
                        .set(UiCaseStepPO::getUpdateTime, TimeUtils.now()));
            }
        }
    }
}
