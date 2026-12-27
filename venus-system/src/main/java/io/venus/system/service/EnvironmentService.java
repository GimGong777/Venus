package io.venus.system.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import io.venus.auth.security.CurrentUser;
import io.venus.common.error.BizException;
import io.venus.common.error.ErrorCode;
import io.venus.common.model.KeyValue;
import io.venus.common.util.IdUtils;
import io.venus.common.util.TimeUtils;
import io.venus.system.dto.EnvironmentDTO;
import io.venus.system.dto.EnvironmentRequest;
import io.venus.system.entity.po.EnvironmentPO;
import io.venus.system.mapper.EnvironmentMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/** 全局环境：与环境已解耦项目，所有登录用户可读可管理（登录由过滤链保证）。 */
@Service
public class EnvironmentService {

    /** 与场景/用例变量名规则一致。 */
    private static final Pattern VAR_NAME = Pattern.compile("^[A-Za-z_][A-Za-z0-9_.-]*$");

    private final EnvironmentMapper environmentMapper;

    public EnvironmentService(EnvironmentMapper environmentMapper) {
        this.environmentMapper = environmentMapper;
    }

    public List<EnvironmentDTO> list() {
        return environmentMapper.selectList(Wrappers.<EnvironmentPO>lambdaQuery()
                        .orderByAsc(EnvironmentPO::getName))
                .stream().map(EnvironmentDTO::of).toList();
    }

    @Transactional
    public String create(EnvironmentRequest req) {
        validate(req);
        String name = req.name().trim();
        checkNameUnique(name, null);
        LocalDateTime now = TimeUtils.now();
        EnvironmentPO env = new EnvironmentPO();
        env.setId(IdUtils.uuid());
        env.setName(name);
        env.setBaseUrl(normalizeBaseUrl(req.baseUrl()));
        env.setHeaders(orEmptyHeaders(req.headers()));
        env.setVariables(orEmptyVariables(req.variables()));
        env.setEnable(req.enable() == null || req.enable());
        env.setCreateBy(CurrentUser.idOrSystem());
        env.setUpdateBy(env.getCreateBy());
        env.setCreateTime(now);
        env.setUpdateTime(now);
        environmentMapper.insert(env);
        return env.getId();
    }

    public void update(String id, EnvironmentRequest req) {
        EnvironmentPO env = require(id);
        validate(req);
        String name = req.name().trim();
        checkNameUnique(name, id);
        env.setName(name);
        env.setBaseUrl(normalizeBaseUrl(req.baseUrl()));
        env.setHeaders(orEmptyHeaders(req.headers()));
        env.setVariables(orEmptyVariables(req.variables()));
        env.setEnable(req.enable() == null ? Boolean.TRUE.equals(env.getEnable()) : req.enable());
        env.setUpdateBy(CurrentUser.idOrSystem());
        env.setUpdateTime(TimeUtils.now());
        environmentMapper.updateById(env);
    }

    /** 删除环境。 */
    public void delete(String id) {
        require(id);
        environmentMapper.deleteById(id);
    }

    public EnvironmentPO require(String id) {
        EnvironmentPO env = id == null ? null : environmentMapper.selectById(id);
        if (env == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "环境不存在");
        }
        return env;
    }

    /** 执行/调试时使用：环境必须存在且处于启用状态（环境为全局资源，不再校验项目归属）。 */
    public EnvironmentPO requireEnabled(String environmentId) {
        EnvironmentPO env = require(environmentId);
        if (!Boolean.TRUE.equals(env.getEnable())) {
            throw new BizException(ErrorCode.CONFLICT, "环境已禁用");
        }
        return env;
    }

    /** 去掉末尾斜杠，便于与接口路径直接拼接。 */
    public static String normalizeBaseUrl(String baseUrl) {
        String url = baseUrl.trim();
        while (url.length() > 1 && url.endsWith("/")) {
            url = url.substring(0, url.length() - 1);
        }
        return url;
    }

    private void checkNameUnique(String name, String excludeId) {
        Long count = environmentMapper.selectCount(Wrappers.<EnvironmentPO>lambdaQuery()
                .eq(EnvironmentPO::getName, name)
                .ne(excludeId != null, EnvironmentPO::getId, excludeId));
        if (count != null && count > 0) {
            throw new BizException(ErrorCode.CONFLICT, "环境名已存在");
        }
    }

    private static void validate(EnvironmentRequest req) {
        String url = req.baseUrl().trim().toLowerCase(Locale.ROOT);
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            throw new BizException(ErrorCode.INVALID_PARAM, "baseUrl 必须以 http:// 或 https:// 开头");
        }
        if (req.headers() != null) {
            for (KeyValue kv : req.headers()) {
                if (kv == null || kv.key() == null || kv.key().isBlank()) {
                    throw new BizException(ErrorCode.INVALID_PARAM, "Header 名不能为空");
                }
            }
        }
        if (req.variables() != null) {
            for (String name : req.variables().keySet()) {
                if (name == null || !VAR_NAME.matcher(name).matches()) {
                    throw new BizException(ErrorCode.INVALID_PARAM, "变量名不合法: " + name);
                }
            }
        }
    }

    private static List<KeyValue> orEmptyHeaders(List<KeyValue> headers) {
        return headers == null ? new ArrayList<>() : headers;
    }

    private static Map<String, String> orEmptyVariables(Map<String, String> variables) {
        return variables == null ? new LinkedHashMap<>() : variables;
    }
}
