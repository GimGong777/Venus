package io.venus.ui.e2e;

import io.venus.system.entity.po.EnvironmentPO;
import io.venus.ui.entity.po.UiCasePO;
import io.venus.ui.entity.po.UiCaseStepPO;
import io.venus.ui.dto.UiCaseResult;

import java.util.List;
import java.util.Map;

/**
 * UI 执行接口，venus-execution 只依赖它，不感知底层引擎（当前实现为 e2e 子进程）。
 */
public interface UiCaseExecutor {

    /**
     * 执行一个已保存的 UI 用例（同步阻塞）：实现内部按 caseId 加载启用的步骤。
     *
     * @param reportId 非 null 表示正式执行：截图落盘并在结果里返回 screenshotPath；
     *                 null 表示调试：截图以 Base64 返回，不落盘
     */
    UiCaseResult execute(UiCasePO uiCase, EnvironmentPO env, Map<String, String> caseVariables, String reportId);

    /**
     * 执行步骤已在外部加载的 UI 用例：UI 调试未保存的草稿时步骤不在数据库里，由调用方传入。
     */
    UiCaseResult execute(UiCasePO uiCase, List<UiCaseStepPO> steps, EnvironmentPO env,
                         Map<String, String> caseVariables, String reportId);

    /**
     * 请求停止正在执行的 UI 用例：在步骤之间生效；10s 内子进程未退出则强制结束。
     * 只作用于正式执行（reportId != null），不影响调试；没有在途执行时无操作。
     */
    default void requestStop() {
    }
}
