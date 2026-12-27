package io.venus.api.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import io.venus.api.service.ApiDefinitionService;
import io.venus.auth.security.CurrentUser;
import io.venus.common.error.BizException;
import io.venus.common.error.ErrorCode;
import io.venus.common.util.IdUtils;
import io.venus.common.util.TimeUtils;
import io.venus.auth.service.ProjectAccessService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import io.venus.api.dto.ScenarioStepRequest;
import io.venus.api.entity.po.ScenarioPO;
import io.venus.api.entity.po.ScenarioStepPO;
import io.venus.api.mapper.ScenarioStepMapper;

/** 场景步骤的增删改与排序；sort 由服务端维护，新增追加到末尾，删除后重新连续编号。 */
@Service
public class ScenarioStepService {

    /** 与 venus.execution.max-steps-per-scenario 的默认值一致，保存时拒绝超限。 */
    public static final int MAX_STEPS = 100;

    private static final Pattern VAR_NAME = Pattern.compile("^[A-Za-z_][A-Za-z0-9_.-]*$");

    private final ScenarioStepMapper scenarioStepMapper;
    private final ScenarioService scenarioService;
    private final ApiDefinitionService apiDefinitionService;
    private final ProjectAccessService access;

    public ScenarioStepService(ScenarioStepMapper scenarioStepMapper, ScenarioService scenarioService,
                               ApiDefinitionService apiDefinitionService, ProjectAccessService access) {
        this.scenarioStepMapper = scenarioStepMapper;
        this.scenarioService = scenarioService;
        this.apiDefinitionService = apiDefinitionService;
        this.access = access;
    }

    @Transactional
    public String add(String scenarioId, ScenarioStepRequest req) {
        ScenarioPO scenario = requireAccessible(scenarioId);
        Long count = scenarioStepMapper.selectCount(
                Wrappers.<ScenarioStepPO>lambdaQuery().eq(ScenarioStepPO::getScenarioId, scenarioId));
        if (count != null && count >= MAX_STEPS) {
            throw new BizException(ErrorCode.INVALID_PARAM, "单个场景最多 " + MAX_STEPS + " 个步骤");
        }
        LocalDateTime now = TimeUtils.now();
        String operator = CurrentUser.idOrSystem();
        ScenarioStepPO step = new ScenarioStepPO();
        step.setId(IdUtils.uuid());
        step.setScenarioId(scenarioId);
        step.setSort((int) (count == null ? 0 : count) + 1);
        step.setCreateBy(operator);
        step.setUpdateBy(operator);
        step.setCreateTime(now);
        step.setUpdateTime(now);
        apply(step, req, scenario.getProjectId());
        scenarioStepMapper.insert(step);
        return step.getId();
    }

    /** 更新步骤内容；保留 ID、sort、createBy、createTime，刷新 updateBy、updateTime。 */
    @Transactional
    public void update(String scenarioId, String stepId, ScenarioStepRequest req) {
        ScenarioPO scenario = requireAccessible(scenarioId);
        ScenarioStepPO existing = requireStep(scenarioId, stepId);
        ScenarioStepPO step = new ScenarioStepPO();
        step.setId(existing.getId());
        step.setScenarioId(scenarioId);
        step.setSort(existing.getSort());
        step.setCreateBy(existing.getCreateBy());
        step.setCreateTime(existing.getCreateTime());
        step.setUpdateBy(CurrentUser.idOrSystem());
        step.setUpdateTime(TimeUtils.now());
        apply(step, req, scenario.getProjectId());
        scenarioStepMapper.updateById(step);
    }

    @Transactional
    public void delete(String scenarioId, String stepId) {
        requireAccessible(scenarioId);
        requireStep(scenarioId, stepId);
        scenarioStepMapper.deleteById(stepId);
        renumber(scenarioId);
    }

    /** 整体重排：stepIds 必须与场景现有步骤一一对应。 */
    @Transactional
    public void reorder(String scenarioId, List<String> stepIds) {
        requireAccessible(scenarioId);
        List<ScenarioStepPO> steps = scenarioService.listSteps(scenarioId);
        Map<String, ScenarioStepPO> byId = steps.stream()
                .collect(Collectors.toMap(ScenarioStepPO::getId, Function.identity()));
        Set<String> given = stepIds == null ? Set.of() : new HashSet<>(stepIds);
        if (stepIds == null || stepIds.size() != steps.size() || given.size() != stepIds.size()
                || !given.equals(byId.keySet())) {
            throw new BizException(ErrorCode.INVALID_PARAM, "stepIds 必须与场景现有步骤一一对应");
        }
        for (int i = 0; i < stepIds.size(); i++) {
            ScenarioStepPO step = byId.get(stepIds.get(i));
            if (!Integer.valueOf(i + 1).equals(step.getSort())) {
                scenarioStepMapper.update(null, Wrappers.<ScenarioStepPO>lambdaUpdate()
                        .eq(ScenarioStepPO::getId, step.getId()).set(ScenarioStepPO::getSort, i + 1)
                        .set(ScenarioStepPO::getUpdateBy, CurrentUser.idOrSystem())
                        .set(ScenarioStepPO::getUpdateTime, TimeUtils.now()));
            }
        }
    }

    private ScenarioPO requireAccessible(String scenarioId) {
        ScenarioPO scenario = scenarioService.require(scenarioId);
        access.requireMember(scenario.getProjectId());
        return scenario;
    }

    private ScenarioStepPO requireStep(String scenarioId, String stepId) {
        ScenarioStepPO step = stepId == null ? null : scenarioStepMapper.selectById(stepId);
        if (step == null || !scenarioId.equals(step.getScenarioId())) {
            throw new BizException(ErrorCode.NOT_FOUND, "步骤不存在");
        }
        return step;
    }

    private void apply(ScenarioStepPO step, ScenarioStepRequest req, String projectId) {
        String type = req.type().trim().toUpperCase(Locale.ROOT);
        if (ScenarioStepPO.TYPE_API.equals(type)) {
            if (req.apiId() == null || req.apiId().isBlank()) {
                throw new BizException(ErrorCode.INVALID_PARAM, "API 步骤必须选择接口");
            }
            apiDefinitionService.requireInProject(projectId, req.apiId());
            step.setApiId(req.apiId());
            step.setDelayMs(null);
        } else if (ScenarioStepPO.TYPE_DELAY.equals(type)) {
            Integer delay = req.delayMs();
            if (delay == null || delay < 1 || delay > 60000) {
                throw new BizException(ErrorCode.INVALID_PARAM, "延时必须为 1~60000 毫秒");
            }
            step.setApiId(null);
            step.setDelayMs(delay);
        } else {
            throw new BizException(ErrorCode.INVALID_PARAM, "步骤类型只能是 API 或 DELAY");
        }
        Map<String, String> variables = req.variables() == null ? new LinkedHashMap<>() : req.variables();
        for (String name : variables.keySet()) {
            if (name == null || !VAR_NAME.matcher(name).matches()) {
                throw new BizException(ErrorCode.INVALID_PARAM, "变量名不合法: " + name);
            }
        }
        step.setName(req.name().trim());
        step.setType(type);
        step.setVariables(variables);
        step.setEnable(req.enable() == null || req.enable());
    }

    private void renumber(String scenarioId) {
        List<ScenarioStepPO> steps = scenarioService.listSteps(scenarioId);
        for (int i = 0; i < steps.size(); i++) {
            ScenarioStepPO step = steps.get(i);
            if (!Integer.valueOf(i + 1).equals(step.getSort())) {
                scenarioStepMapper.update(null, Wrappers.<ScenarioStepPO>lambdaUpdate()
                        .eq(ScenarioStepPO::getId, step.getId()).set(ScenarioStepPO::getSort, i + 1)
                        .set(ScenarioStepPO::getUpdateBy, CurrentUser.idOrSystem())
                        .set(ScenarioStepPO::getUpdateTime, TimeUtils.now()));
            }
        }
    }
}
