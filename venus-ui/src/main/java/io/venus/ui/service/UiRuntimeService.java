package io.venus.ui.service;

import io.venus.ui.dto.RuntimeStatus;
import io.venus.ui.e2e.E2eRuntimeInspector;
import org.springframework.stereotype.Service;

/** UI 运行时状态（GET /api/ui/runtime-status）：已登录即可访问。 */
@Service
public class UiRuntimeService {

    private final E2eRuntimeInspector inspector;

    public UiRuntimeService(E2eRuntimeInspector inspector) {
        this.inspector = inspector;
    }

    public RuntimeStatus status() {
        return inspector.inspect();
    }
}
