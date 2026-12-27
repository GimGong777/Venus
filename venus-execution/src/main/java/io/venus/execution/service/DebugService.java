package io.venus.execution.service;

import io.venus.api.entity.po.ApiDefinitionPO;
import io.venus.api.dto.ApiDefinitionRequest;
import io.venus.api.service.ApiDefinitionService;
import io.venus.common.error.BizException;
import io.venus.common.error.ErrorCode;
import io.venus.common.template.VariableContext;
import io.venus.execution.config.ExecutionProperties;
import io.venus.execution.engine.ApiRequestExecutor;
import io.venus.execution.engine.HttpApiRequestExecutor;
import io.venus.execution.dto.ResponseData;
import io.venus.execution.dto.StepResult;
import io.venus.execution.service.ReportService;
import io.venus.auth.service.ProjectAccessService;
import io.venus.system.entity.po.EnvironmentPO;
import io.venus.system.service.EnvironmentService;
import org.springframework.stereotype.Service;
import io.venus.execution.dto.ApiDebugRequest;

/** 接口调试：组装一次执行，复用 ApiRequestExecutor，不落库。 */
@Service
public class DebugService {

    private final ProjectAccessService access;
    private final ApiDefinitionService apiDefinitionService;
    private final EnvironmentService environmentService;
    private final ApiRequestExecutor apiRequestExecutor;
    private final ExecutionProperties properties;

    public DebugService(ProjectAccessService access, ApiDefinitionService apiDefinitionService,
                        EnvironmentService environmentService, ApiRequestExecutor apiRequestExecutor,
                        ExecutionProperties properties) {
        this.access = access;
        this.apiDefinitionService = apiDefinitionService;
        this.environmentService = environmentService;
        this.apiRequestExecutor = apiRequestExecutor;
        this.properties = properties;
    }

    public StepResult execute(String projectId, ApiDebugRequest req) {
        access.requireProject(projectId);
        access.requireMember(projectId);
        boolean hasId = notBlank(req.apiId());
        boolean hasDefinition = req.definition() != null;
        if (hasId == hasDefinition) {
            throw new BizException(ErrorCode.INVALID_PARAM, "apiId 与 definition 必须二选一");
        }
        ApiDefinitionPO def = hasId
                ? apiDefinitionService.requireInProject(projectId, req.apiId())
                : apiDefinitionService.build(req.definition());
        def.setProjectId(projectId);

        EnvironmentPO env = null;
        if (notBlank(req.environmentId())) {
            env = environmentService.requireEnabled(req.environmentId());
        } else if (!HttpApiRequestExecutor.isAbsoluteUrl(nvl(def.getPath()))) {
            throw new BizException(ErrorCode.INVALID_PARAM, "未指定环境时，path 必须是完整 URL");
        }
        StepResult result = apiRequestExecutor.execute(def, env, new VariableContext());
        return forResponse(result);
    }

    /** 响应体按入库上限截断后返回，与报告的口径一致；断言用的是完整响应。 */
    private StepResult forResponse(StepResult result) {
        ResponseData response = result.response();
        if (response == null) {
            return result;
        }
        int max = properties.getMaxStoreBytes();
        String body = response.body();
        if (body == null || body.length() <= max) {
            return result;
        }
        ResponseData truncated = new ResponseData(response.status(), response.headers(),
                body.substring(0, max) + ReportService.TRUNCATED_MARK, true);
        return new StepResult(result.status(), result.errorMessage(), result.request(), truncated,
                result.durationMs(), result.assertions(), result.extractors());
    }

    private static boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }

    private static String nvl(String value) {
        return value == null ? "" : value;
    }
}
