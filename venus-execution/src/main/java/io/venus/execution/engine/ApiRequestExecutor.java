package io.venus.execution.engine;

import io.venus.api.entity.po.ApiDefinitionPO;
import io.venus.common.template.VariableContext;
import io.venus.system.entity.po.EnvironmentPO;
import io.venus.execution.dto.StepResult;

/** 接口请求执行器：解析变量、发请求、执行断言与提取。传输层失败以 FAILED 的结果返回，不抛异常。 */
public interface ApiRequestExecutor {

    StepResult execute(ApiDefinitionPO def, EnvironmentPO env, VariableContext ctx);
}
