package io.venus.execution.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import io.venus.api.service.ApiDefinitionService;
import io.venus.api.service.ScenarioService;
import io.venus.common.api.PageQuery;
import io.venus.common.api.PageResult;
import io.venus.common.error.BizException;
import io.venus.common.error.ErrorCode;
import io.venus.auth.security.CurrentUser;
import io.venus.common.util.IdUtils;
import io.venus.common.util.TimeUtils;
import io.venus.execution.config.ExecutionProperties;
import io.venus.auth.service.ProjectAccessService;
import io.venus.system.db.Pages;
import io.venus.system.entity.po.EnvironmentPO;
import io.venus.system.service.EnvironmentService;
import io.venus.ui.service.UiCaseService;
import io.venus.ui.e2e.UiCaseExecutor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import io.venus.execution.dto.ExecTaskCreateRequest;
import io.venus.execution.dto.ExecTaskDTO;
import io.venus.execution.dto.ExecTaskItemDTO;
import io.venus.execution.dto.ExecTaskItemRequest;
import io.venus.execution.entity.po.ExecTaskPO;
import io.venus.execution.entity.po.ExecTaskItemPO;
import io.venus.execution.mapper.ExecTaskItemMapper;
import io.venus.execution.mapper.ExecTaskMapper;

/** 执行任务的创建、查询、领取与停止（详细设计 6.4.2、8.2）。 */
@Slf4j
@Service
public class ExecTaskService {

    public static final String TYPE_API = "API";
    public static final String TYPE_SCENARIO = "SCENARIO";
    public static final String TYPE_UI_CASE = "UI_CASE";

    private final ExecTaskMapper execTaskMapper;
    private final ExecTaskItemMapper execTaskItemMapper;
    private final ProjectAccessService access;
    private final EnvironmentService environmentService;
    private final ApiDefinitionService apiDefinitionService;
    private final ScenarioService scenarioService;
    private final UiCaseService uiCaseService;
    private final UiCaseExecutor uiCaseExecutor;
    private final ExecutionProperties properties;

    public ExecTaskService(ExecTaskMapper execTaskMapper, ExecTaskItemMapper execTaskItemMapper,
                           ProjectAccessService access, EnvironmentService environmentService,
                           ApiDefinitionService apiDefinitionService, ScenarioService scenarioService,
                           UiCaseService uiCaseService, UiCaseExecutor uiCaseExecutor,
                           ExecutionProperties properties) {
        this.execTaskMapper = execTaskMapper;
        this.execTaskItemMapper = execTaskItemMapper;
        this.access = access;
        this.environmentService = environmentService;
        this.apiDefinitionService = apiDefinitionService;
        this.scenarioService = scenarioService;
        this.uiCaseService = uiCaseService;
        this.uiCaseExecutor = uiCaseExecutor;
        this.properties = properties;
    }

    /** 创建任务：校验环境与资源归属，写入环境快照，任务与任务项均为 PENDING。 */
    @Transactional
    public String create(String projectId, ExecTaskCreateRequest req) {
        access.requireProject(projectId);
        access.requireMember(projectId);
        EnvironmentPO env = environmentService.requireEnabled(req.environmentId());
        List<ExecTaskItemRequest> items = req.items();
        if (items.size() > properties.getMaxItemsPerTask()) {
            throw new BizException(ErrorCode.INVALID_PARAM, "单个任务最多 " + properties.getMaxItemsPerTask() + " 个执行项");
        }
        // 先校验完再落库；MVP 允许同一资源重复选择
        List<String[]> resources = new ArrayList<>(items.size());
        for (ExecTaskItemRequest item : items) {
            if (item == null) {
                throw new BizException(ErrorCode.INVALID_PARAM, "执行项不能为空");
            }
            String type = item.type().trim().toUpperCase(Locale.ROOT);
            String name = switch (type) {
                case TYPE_API -> apiDefinitionService.requireInProject(projectId, item.id()).getName();
                case TYPE_SCENARIO -> scenarioService.requireInProject(projectId, item.id()).getName();
                case TYPE_UI_CASE -> uiCaseService.requireInProject(projectId, item.id()).getName();
                default -> throw new BizException(ErrorCode.INVALID_PARAM, "未知的资源类型: " + item.type());
            };
            resources.add(new String[]{type, item.id(), name});
        }

        LocalDateTime now = TimeUtils.now();
        ExecTaskPO task = new ExecTaskPO();
        task.setId(IdUtils.uuid());
        task.setProjectId(projectId);
        task.setEnvironmentId(env.getId());
        task.setEnvironmentSnapshot(snapshot(env));
        task.setName(req.name().trim());
        task.setStatus(ExecTaskPO.PENDING);
        task.setStopRequested(false);
        task.setStopOnFailure(Boolean.TRUE.equals(req.stopOnFailure()));
        task.setTotal(resources.size());
        task.setSuccess(0);
        task.setFailed(0);
        String operator = CurrentUser.idOrSystem();
        task.setCreateBy(operator);
        task.setUpdateBy(operator);
        task.setCreateTime(now);
        task.setUpdateTime(now);
        execTaskMapper.insert(task);

        int sort = 1;
        for (String[] resource : resources) {
            ExecTaskItemPO item = new ExecTaskItemPO();
            item.setId(IdUtils.uuid());
            item.setTaskId(task.getId());
            item.setSort(sort++);
            item.setResourceType(resource[0]);
            item.setResourceId(resource[1]);
            item.setResourceName(resource[2]);
            item.setStatus(ExecTaskItemPO.PENDING);
            item.setCreateBy(operator);
            item.setUpdateBy(operator);
            item.setCreateTime(now);
            item.setUpdateTime(now);
            execTaskItemMapper.insert(item);
        }
        return task.getId();
    }

    /** 项目内任务列表，按创建时间倒序，不带任务项。 */
    public PageResult<ExecTaskDTO> page(String projectId, PageQuery page) {
        access.requireMember(projectId);
        LambdaQueryWrapper<ExecTaskPO> query = Wrappers.<ExecTaskPO>lambdaQuery()
                .eq(ExecTaskPO::getProjectId, projectId)
                .orderByDesc(ExecTaskPO::getCreateTime);
        return Pages.of(execTaskMapper, query, page).map(t -> ExecTaskDTO.of(t, List.of()));
    }

    /** 任务详情，含全部任务项。 */
    public ExecTaskDTO get(String taskId) {
        ExecTaskPO task = require(taskId);
        access.requireMember(task.getProjectId());
        return ExecTaskDTO.of(task, listItems(taskId).stream().map(ExecTaskItemDTO::of).toList());
    }

    public List<ExecTaskItemPO> listItems(String taskId) {
        return execTaskItemMapper.selectList(Wrappers.<ExecTaskItemPO>lambdaQuery()
                .eq(ExecTaskItemPO::getTaskId, taskId).orderByAsc(ExecTaskItemPO::getSort));
    }

    /**
     * 停止任务：PENDING 立即置 STOPPED 并跳过全部任务项；RUNNING 只置停止标记，
     * 由执行线程在检查点停止，并通知在途的 UI 子进程在步骤间结束。
     */
    @Transactional
    public void requestStop(String taskId) {
        ExecTaskPO task = require(taskId);
        access.requireMember(task.getProjectId());
        if (ExecTaskPO.PENDING.equals(task.getStatus())) {
            LocalDateTime now = TimeUtils.now();
            String operator = CurrentUser.idOrSystem();
            int updated = execTaskMapper.update(null, Wrappers.<ExecTaskPO>lambdaUpdate()
                    .eq(ExecTaskPO::getId, taskId)
                    .eq(ExecTaskPO::getStatus, ExecTaskPO.PENDING)
                    .set(ExecTaskPO::getStatus, ExecTaskPO.STOPPED)
                    .set(ExecTaskPO::getStopRequested, true)
                    .set(ExecTaskPO::getMessage, "任务已停止")
                    .set(ExecTaskPO::getUpdateBy, operator)
                    .set(ExecTaskPO::getUpdateTime, now)
                    .set(ExecTaskPO::getStartTime, now)
                    .set(ExecTaskPO::getEndTime, now));
            if (updated > 0) {
                execTaskItemMapper.update(null, Wrappers.<ExecTaskItemPO>lambdaUpdate()
                        .eq(ExecTaskItemPO::getTaskId, taskId)
                        .eq(ExecTaskItemPO::getStatus, ExecTaskItemPO.PENDING)
                        .set(ExecTaskItemPO::getStatus, ExecTaskItemPO.SKIPPED)
                        .set(ExecTaskItemPO::getErrorMessage, "任务已停止")
                        .set(ExecTaskItemPO::getUpdateBy, operator)
                        .set(ExecTaskItemPO::getUpdateTime, now));
                return;
            }
            // 更新没命中：任务刚被调度器领取
            task = require(taskId);
        }
        if (!ExecTaskPO.RUNNING.equals(task.getStatus())) {
            throw new BizException(ErrorCode.TASK_STATE_INVALID, "任务已结束，不能停止");
        }
        execTaskMapper.update(null, Wrappers.<ExecTaskPO>lambdaUpdate()
                .eq(ExecTaskPO::getId, taskId)
                .set(ExecTaskPO::getStopRequested, true)
                .set(ExecTaskPO::getUpdateBy, CurrentUser.idOrSystem())
                .set(ExecTaskPO::getUpdateTime, TimeUtils.now()));
        uiCaseExecutor.requestStop();
    }

    /** 调度器领取下一个任务：事务 + FOR UPDATE SKIP LOCKED，领取后立即置 RUNNING。 */
    @Transactional
    public String claimNextTask() {
        Long running = execTaskMapper.selectCount(
                Wrappers.<ExecTaskPO>lambdaQuery().eq(ExecTaskPO::getStatus, ExecTaskPO.RUNNING));
        if (running != null && running > 0) {
            return null;
        }
        ExecTaskPO task = execTaskMapper.selectOne(Wrappers.<ExecTaskPO>lambdaQuery()
                .select(ExecTaskPO::getId)
                .eq(ExecTaskPO::getStatus, ExecTaskPO.PENDING)
                .orderByAsc(ExecTaskPO::getCreateTime)
                .last("LIMIT 1 FOR UPDATE SKIP LOCKED"));
        if (task == null) {
            return null;
        }
        LocalDateTime now = TimeUtils.now();
        execTaskMapper.update(null, Wrappers.<ExecTaskPO>lambdaUpdate()
                .eq(ExecTaskPO::getId, task.getId())
                .eq(ExecTaskPO::getStatus, ExecTaskPO.PENDING)
                .set(ExecTaskPO::getStatus, ExecTaskPO.RUNNING)
                .set(ExecTaskPO::getUpdateBy, CurrentUser.idOrSystem())
                .set(ExecTaskPO::getUpdateTime, now)
                .set(ExecTaskPO::getStartTime, now));
        return task.getId();
    }

    public boolean isStopRequested(String taskId) {
        ExecTaskPO task = execTaskMapper.selectById(taskId);
        return task != null && Boolean.TRUE.equals(task.getStopRequested());
    }

    public ExecTaskPO require(String taskId) {
        ExecTaskPO task = taskId == null ? null : execTaskMapper.selectById(taskId);
        if (task == null) {
            throw new BizException(ErrorCode.TASK_NOT_FOUND);
        }
        return task;
    }

    /** 只保留执行需要的字段，保证任务可复现且不随环境后续修改而变化。 */
    private static EnvironmentPO snapshot(EnvironmentPO env) {
        EnvironmentPO snapshot = new EnvironmentPO();
        snapshot.setId(env.getId());
        snapshot.setName(env.getName());
        snapshot.setBaseUrl(env.getBaseUrl());
        snapshot.setHeaders(env.getHeaders());
        snapshot.setVariables(env.getVariables());
        snapshot.setEnable(true);
        return snapshot;
    }
}
