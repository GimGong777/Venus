package io.venus.api.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import io.venus.api.dto.AssertionDef;
import io.venus.api.dto.ExtractorDef;
import io.venus.common.api.PageQuery;
import io.venus.common.api.PageResult;
import io.venus.common.error.BizException;
import io.venus.common.error.ErrorCode;
import io.venus.common.model.KeyValue;
import io.venus.auth.security.CurrentUser;
import io.venus.common.util.IdUtils;
import io.venus.common.util.JsonUtils;
import io.venus.common.util.TimeUtils;
import io.venus.auth.service.ProjectAccessService;
import io.venus.system.db.Pages;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import io.venus.api.dto.ApiDefinitionDTO;
import io.venus.api.dto.ApiDefinitionRequest;
import io.venus.api.entity.po.ApiDefinitionPO;
import io.venus.api.mapper.ApiDefinitionMapper;

/** 接口定义 CRUD；项目成员即可增删改查。 */
@Service
public class ApiDefinitionService {

    /** 保存时的请求体上限。 */
    static final int MAX_BODY_BYTES = 512 * 1024;
    private static final Pattern VAR_NAME = Pattern.compile("^[A-Za-z_][A-Za-z0-9_.-]*$");
    /** 写在引号外面的 {{var}}（如 {"id": {{userId}}}），校验 JSON 时先替换成字符串占位符。 */
    private static final Pattern UNQUOTED_VAR = Pattern.compile("(?<!\")\\{\\{\\s*[A-Za-z0-9_.$-]+\\s*\\}\\}(?!\")");

    private final ApiDefinitionMapper apiDefinitionMapper;
    private final ProjectAccessService access;

    public ApiDefinitionService(ApiDefinitionMapper apiDefinitionMapper, ProjectAccessService access) {
        this.apiDefinitionMapper = apiDefinitionMapper;
        this.access = access;
    }

    /** 按 update_time 倒序，keyword 模糊匹配接口名。 */
    public PageResult<ApiDefinitionDTO> page(String projectId, PageQuery page) {
        access.requireMember(projectId);
        LambdaQueryWrapper<ApiDefinitionPO> query = Wrappers.<ApiDefinitionPO>lambdaQuery()
                .eq(ApiDefinitionPO::getProjectId, projectId)
                .like(page.hasKeyword(), ApiDefinitionPO::getName, page.keyword())
                .orderByDesc(ApiDefinitionPO::getUpdateTime);
        return Pages.of(apiDefinitionMapper, query, page).map(ApiDefinitionDTO::of);
    }

    public ApiDefinitionDTO get(String id) {
        ApiDefinitionPO def = require(id);
        access.requireMember(def.getProjectId());
        return ApiDefinitionDTO.of(def);
    }

    /** 只校验并填充字段，不落库：创建接口与“未保存的内容直接调试”共用。 */
    public ApiDefinitionPO build(ApiDefinitionRequest req) {
        ApiDefinitionPO def = new ApiDefinitionPO();
        apply(def, req);
        return def;
    }

    @Transactional
    public String create(String projectId, ApiDefinitionRequest req) {
        access.requireProject(projectId);
        access.requireMember(projectId);
        ApiDefinitionPO def = build(req);
        checkNameUnique(projectId, def.getName(), null);
        LocalDateTime now = TimeUtils.now();
        def.setId(IdUtils.uuid());
        def.setProjectId(projectId);
        def.setCreateBy(CurrentUser.idOrSystem());
        def.setUpdateBy(def.getCreateBy());
        def.setCreateTime(now);
        def.setUpdateTime(now);
        apiDefinitionMapper.insert(def);
        return def.getId();
    }

    public void update(String id, ApiDefinitionRequest req) {
        ApiDefinitionPO def = require(id);
        access.requireMember(def.getProjectId());
        apply(def, req);
        checkNameUnique(def.getProjectId(), def.getName(), id);
        def.setUpdateBy(CurrentUser.idOrSystem());
        def.setUpdateTime(TimeUtils.now());
        apiDefinitionMapper.updateById(def);
        // updateById 会跳过 null 字段，请求体清空时需要显式置空
        if (def.getBody() == null) {
            apiDefinitionMapper.update(null, Wrappers.<ApiDefinitionPO>lambdaUpdate()
                    .eq(ApiDefinitionPO::getId, id).set(ApiDefinitionPO::getBody, null));
        }
    }

    /** 删除接口。 */
    public void delete(String id) {
        ApiDefinitionPO def = require(id);
        access.requireMember(def.getProjectId());
        apiDefinitionMapper.deleteById(id);
    }

    public ApiDefinitionPO require(String id) {
        ApiDefinitionPO def = id == null ? null : apiDefinitionMapper.selectById(id);
        if (def == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "接口不存在");
        }
        return def;
    }

    /** 执行引擎取接口定义，统一返回 4001。 */
    public ApiDefinitionPO getForExecution(String id) {
        ApiDefinitionPO def = id == null ? null : apiDefinitionMapper.selectById(id);
        if (def == null) {
            throw new BizException(ErrorCode.API_NOT_FOUND);
        }
        return def;
    }

    /** 创建执行任务时校验：接口必须属于该项目。 */
    public ApiDefinitionPO requireInProject(String projectId, String id) {
        ApiDefinitionPO def = require(id);
        if (!projectId.equals(def.getProjectId())) {
            throw new BizException(ErrorCode.INVALID_PARAM, "接口不属于该项目: " + def.getName());
        }
        return def;
    }

    static void apply(ApiDefinitionPO def, ApiDefinitionRequest req) {
        String method = req.method().trim().toUpperCase(Locale.ROOT);
        if (!ApiDefinitionPO.METHODS.contains(method)) {
            throw new BizException(ErrorCode.INVALID_PARAM, "不支持的 HTTP 方法: " + method);
        }
        String path = req.path().trim();
        String lower = path.toLowerCase(Locale.ROOT);
        boolean absolute = lower.startsWith("http://") || lower.startsWith("https://");
        if (!absolute && !path.startsWith("/")) {
            throw new BizException(ErrorCode.INVALID_PARAM, "相对路径必须以 / 开头，完整 URL 必须是 http/https");
        }
        String bodyType = blankToDefault(req.bodyType(), "NONE").toUpperCase(Locale.ROOT);
        if (!ApiDefinitionPO.BODY_TYPES.contains(bodyType)) {
            throw new BizException(ErrorCode.INVALID_PARAM, "请求体类型只能是 NONE/JSON/FORM/RAW");
        }
        String body = trimToNull(req.body());
        if (body != null) {
            if (body.getBytes(StandardCharsets.UTF_8).length > MAX_BODY_BYTES) {
                throw new BizException(ErrorCode.INVALID_PARAM, "请求体不能超过 512KB");
            }
            if ("JSON".equals(bodyType) && !looksLikeJson(body)) {
                throw new BizException(ErrorCode.INVALID_PARAM, "请求体不是合法的 JSON");
            }
            if ("FORM".equals(bodyType) && !(looksLikeJson(body) && body.startsWith("{"))) {
                throw new BizException(ErrorCode.INVALID_PARAM, "FORM 请求体必须是 JSON 对象");
            }
        }
        if ("NONE".equals(bodyType)) {
            body = null;
        }
        checkKeys("Header", req.headers());
        checkKeys("Query 参数", req.queryParams());
        List<AssertionDef> assertions = withoutNulls(req.assertions());
        for (AssertionDef a : assertions) {
            if (!AssertionDef.isKnownType(a.type())) {
                throw new BizException(ErrorCode.INVALID_PARAM, "不支持的断言类型: " + a.type());
            }
            if (!AssertionDef.supports(a.type(), a.operator())) {
                throw new BizException(ErrorCode.INVALID_PARAM, "断言操作符不适用于该类型: " + a.type() + " / " + a.operator());
            }
            if (AssertionDef.needsExpression(a.type()) && isBlank(a.expression())) {
                throw new BizException(ErrorCode.INVALID_PARAM, "断言缺少 expression: " + a.type());
            }
        }
        List<ExtractorDef> extractors = withoutNulls(req.extractors());
        Set<String> names = new HashSet<>();
        for (ExtractorDef e : extractors) {
            if (!ExtractorDef.TYPES.contains(e.type())) {
                throw new BizException(ErrorCode.INVALID_PARAM, "不支持的提取器类型: " + e.type());
            }
            if (isBlank(e.name()) || !VAR_NAME.matcher(e.name()).matches()) {
                throw new BizException(ErrorCode.INVALID_PARAM, "提取变量名不合法: " + e.name());
            }
            if (!names.add(e.name())) {
                throw new BizException(ErrorCode.INVALID_PARAM, "提取变量名重复: " + e.name());
            }
            if (isBlank(e.expression())) {
                throw new BizException(ErrorCode.INVALID_PARAM, "提取器缺少 expression: " + e.name());
            }
        }
        int timeout = req.timeoutMs() == null ? ApiDefinitionPO.DEFAULT_TIMEOUT_MS : req.timeoutMs();
        if (timeout < 1000 || timeout > 120000) {
            throw new BizException(ErrorCode.INVALID_PARAM, "超时时间必须为 1000~120000 毫秒");
        }
        String status = blankToDefault(req.status(), "READY").toUpperCase(Locale.ROOT);
        if (!ApiDefinitionPO.STATUSES.contains(status)) {
            throw new BizException(ErrorCode.INVALID_PARAM, "状态只能是 DRAFT 或 READY");
        }
        def.setName(req.name().trim());
        def.setMethod(method);
        def.setPath(path);
        def.setHeaders(withoutNulls(req.headers()));
        def.setQueryParams(withoutNulls(req.queryParams()));
        def.setBodyType(bodyType);
        def.setBody(body);
        def.setAssertions(assertions);
        def.setExtractors(extractors);
        def.setTimeoutMs(timeout);
        def.setStatus(status);
        def.setDescription(trimToNull(req.description()));
    }

    /** 允许变量写成裸值：{{var}} 不在引号内时先替换成字符串再判断是否为合法 JSON。 */
    static boolean looksLikeJson(String body) {
        if (isJson(body)) {
            return true;
        }
        return body.contains("{{") && isJson(UNQUOTED_VAR.matcher(body).replaceAll("\"__var__\""));
    }

    private static boolean isJson(String text) {
        try {
            JsonUtils.readTree(text);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static void checkKeys(String label, List<KeyValue> items) {
        for (KeyValue kv : withoutNulls(items)) {
            if (kv.key() == null || kv.key().isBlank()) {
                throw new BizException(ErrorCode.INVALID_PARAM, label + "的 key 不能为空");
            }
        }
    }

    private void checkNameUnique(String projectId, String name, String excludeId) {
        Long count = apiDefinitionMapper.selectCount(Wrappers.<ApiDefinitionPO>lambdaQuery()
                .eq(ApiDefinitionPO::getProjectId, projectId)
                .eq(ApiDefinitionPO::getName, name)
                .ne(excludeId != null, ApiDefinitionPO::getId, excludeId));
        if (count != null && count > 0) {
            throw new BizException(ErrorCode.CONFLICT, "项目内已存在同名接口: " + name);
        }
    }

    private static <T> List<T> withoutNulls(List<T> items) {
        if (items == null) {
            return new ArrayList<>();
        }
        return items.stream().filter(Objects::nonNull).toList();
    }

    private static String blankToDefault(String value, String defaultValue) {
        return isBlank(value) ? defaultValue : value;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String v = value.trim();
        return v.isEmpty() ? null : v;
    }
}
