package io.venus.ui.dto;

import java.time.LocalDateTime;
import io.venus.ui.entity.po.UiCaseStepPO;

public record UiStepDTO(String id, String caseId, Integer sort, String name, String action,
                        String locatorType, String locatorValue, String inputValue, Integer timeoutMs,
                        Boolean screenshot, Boolean enable, LocalDateTime createTime) {

    public static UiStepDTO of(UiCaseStepPO s) {
        return new UiStepDTO(s.getId(), s.getCaseId(), s.getSort(), s.getName(), s.getAction(),
                s.getLocatorType(), s.getLocatorValue(), s.getInputValue(), s.getTimeoutMs(),
                Boolean.TRUE.equals(s.getScreenshot()), Boolean.TRUE.equals(s.getEnable()), s.getCreateTime());
    }
}
