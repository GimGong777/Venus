package io.venus.ui.dto;

import java.util.List;

/** 运行时状态（GET /api/ui/runtime-status 的响应体，也用于启动自检）。 */
public record RuntimeStatus(boolean ready, boolean agentEnabled, String nodeVersion, String e2eVersion,
                            List<RuntimeCheck> checks) {

    public boolean agentReady() {
        return checks.stream().noneMatch(c -> "model".equals(c.id()) && "fail".equals(c.status()));
    }
}
