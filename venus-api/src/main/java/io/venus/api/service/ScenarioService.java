package io.venus.api.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import io.venus.common.error.BizException;
import io.venus.common.error.ErrorCode;
import io.venus.auth.security.CurrentUser;
import io.venus.common.util.IdUtils;
import io.venus.common.util.TimeUtils;
import io.venus.auth.service.ProjectAccessService;
import io.venus.system.service.EnvironmentService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import io.venus.api.dto.ScenarioDTO;
import io.venus.api.dto.ScenarioRequest;
import io.venus.api.dto.ScenarioStepDTO;
import io.venus.api.entity.po.ScenarioPO;
import io.venus.api.entity.po.ScenarioStepPO;
import io.venus.api.mapper.ScenarioMapper;
import io.venus.api.mapper.ScenarioStepMapper;

/** 场景 CRUD；项目成员即可增删改查。步骤的增删改排在 ScenarioStepService。 */
@Service
public class ScenarioService {

    private static final Pattern VAR_NAME = Pattern.compile("^[A-Za-z_][A-Za-z0-9_.-]*$");

    private final ScenarioMapper scenarioMapper;
    private final ScenarioStepMapper scenarioStepMapper;
    private final EnvironmentService environmentService;
    private final ProjectAccessService access;

    public ScenarioService(ScenarioMapper scenarioMapper, ScenarioStepMapper scenarioStepMapper,
                           EnvironmentService environmentService, ProjectAccessService access) {
        this.scenarioMapper = scenarioMapper;
        this.scenarioStepMapper = scenarioStepMapper;
        this.environmentService = environmentService;
        this.access = access;
    }

    /** 按 update_time 倒序，不带步骤。 */
    public List<ScenarioDTO> list(String projectId) {
        access.requireMember(projectId);
        return scenarioMapper.selectList(Wrappers.<ScenarioPO>lambdaQuery()
                        .eq(ScenarioPO::getProjectId, projectId).orderByDesc(ScenarioPO::getUpdateTime))
                .stream().map(s -> ScenarioDTO.of(s, List.of())).toList();
    }

    public ScenarioDTO get(String id) {
        ScenarioPO scenario = require(id);
        access.requireMember(scenario.getProjectId());
        return ScenarioDTO.of(scenario, listSteps(id).stream().map(ScenarioStepDTO::of).toList());
    }

    @Transactional
    public String create(String projectId, ScenarioRequest req) {
        access.requireProject(projectId);
        access.requireMember(projectId);
        ScenarioPO scenario = new ScenarioPO();
        // 先落 projectId：apply 里要用它校验默认环境属于本项目
        scenario.setProjectId(projectId);
        apply(scenario, req);
        LocalDateTime now = TimeUtils.now();
        scenario.setId(IdUtils.uuid());
        scenario.setCreateBy(CurrentUser.idOrSystem());
        scenario.setUpdateBy(scenario.getCreateBy());
        scenario.setCreateTime(now);
        scenario.setUpdateTime(now);
        scenarioMapper.insert(scenario);
        return scenario.getId();
    }

    public void update(String id, ScenarioRequest req) {
        ScenarioPO scenario = require(id);
        access.requireMember(scenario.getProjectId());
        apply(scenario, req);
        scenario.setUpdateBy(CurrentUser.idOrSystem());
        scenario.setUpdateTime(TimeUtils.now());
        scenarioMapper.updateById(scenario);
        // updateById 会跳过 null 字段，描述/默认环境清空时需要显式置空
        if (scenario.getDescription() == null || scenario.getEnvironmentId() == null) {
            scenarioMapper.update(null, Wrappers.<ScenarioPO>lambdaUpdate()
                    .eq(ScenarioPO::getId, id)
                    .set(scenario.getDescription() == null, ScenarioPO::getDescription, null)
                    .set(scenario.getEnvironmentId() == null, ScenarioPO::getEnvironmentId, null));
        }
    }

    /** 删除场景，并清掉其步骤。 */
    @Transactional
    public void delete(String id) {
        ScenarioPO scenario = require(id);
        access.requireMember(scenario.getProjectId());
        scenarioMapper.deleteById(id);
        scenarioStepMapper.delete(Wrappers.<ScenarioStepPO>lambdaQuery().eq(ScenarioStepPO::getScenarioId, id));
    }

    /** 执行引擎读取的步骤，按 sort 升序。 */
    public List<ScenarioStepPO> listSteps(String scenarioId) {
        return scenarioStepMapper.selectList(Wrappers.<ScenarioStepPO>lambdaQuery()
                .eq(ScenarioStepPO::getScenarioId, scenarioId).orderByAsc(ScenarioStepPO::getSort));
    }

    public ScenarioPO require(String id) {
        ScenarioPO scenario = id == null ? null : scenarioMapper.selectById(id);
        if (scenario == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "场景不存在");
        }
        return scenario;
    }

    /** 执行引擎读取场景；不存在抛 404。 */
    public ScenarioPO getForExecution(String id) {
        return require(id);
    }

    /** 创建执行任务时校验：场景必须属于该项目。 */
    public ScenarioPO requireInProject(String projectId, String id) {
        ScenarioPO scenario = require(id);
        if (!projectId.equals(scenario.getProjectId())) {
            throw new BizException(ErrorCode.INVALID_PARAM, "场景不属于该项目: " + scenario.getName());
        }
        return scenario;
    }

    private void apply(ScenarioPO scenario, ScenarioRequest req) {
        String strategy = req.failureStrategy() == null || req.failureStrategy().isBlank()
                ? ScenarioPO.STOP : req.failureStrategy().trim().toUpperCase(Locale.ROOT);
        if (!ScenarioPO.STOP.equals(strategy) && !ScenarioPO.CONTINUE.equals(strategy)) {
            throw new BizException(ErrorCode.INVALID_PARAM, "失败策略只能是 STOP 或 CONTINUE");
        }
        String environmentId = trimToNull(req.environmentId());
        if (environmentId != null) {
            // 环境为全局资源：只校验存在，不再校验项目归属
            environmentService.require(environmentId);
        }
        Map<String, String> variables = req.variables() == null ? new LinkedHashMap<>() : req.variables();
        for (String name : variables.keySet()) {
            if (name == null || !VAR_NAME.matcher(name).matches()) {
                throw new BizException(ErrorCode.INVALID_PARAM, "变量名不合法: " + name);
            }
        }
        scenario.setName(req.name().trim());
        scenario.setDescription(trimToNull(req.description()));
        scenario.setEnvironmentId(environmentId);
        scenario.setVariables(variables);
        scenario.setFailureStrategy(strategy);
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String v = value.trim();
        return v.isEmpty() ? null : v;
    }
}
