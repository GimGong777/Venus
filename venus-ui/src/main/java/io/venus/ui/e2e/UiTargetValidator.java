package io.venus.ui.e2e;

import io.venus.common.error.BizException;
import io.venus.common.error.ErrorCode;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 被测地址校验与回环判定，规则与 e2e 的 app.url 校验对齐：
 * 只放行 http/https；纯 http 只有回环主机才被 e2e 直接接受（否则 INVALID_APP_URL，退出码 2，没有放开的开关）。
 */
public final class UiTargetValidator {

    /** 变量引用 {{name}}，与用例文件前置代码 tpl() 的识别规则一致。 */
    public static final Pattern VAR_REF = Pattern.compile("\\{\\{\\s*([A-Za-z0-9_.$-]+)\\s*\\}\\}");

    private static final Set<String> NAVIGABLE = Set.of("http", "https");
    /** e2e 自身对导航也只放行 http/https/about:blank，这里连 about:blank 也不放行。 */
    private static final List<String> REFUSED_SCHEMES =
            List.of("file:", "javascript:", "data:", "vbscript:", "about:", "blob:", "view-source:", "filesystem:");
    private static final Pattern IPV4_LOOPBACK = Pattern.compile("^127(\\.\\d{1,3}){3}$");

    private UiTargetValidator() {
    }

    /** 校验后的被测地址；base 为去掉末尾斜杠、协议小写的绝对地址。 */
    public record Target(URI base, boolean loopback) {
        /** 非回环的纯 http 地址：e2e 不接受，必须经回环转发。 */
        public boolean needsForward() {
            return !loopback && "http".equalsIgnoreCase(base.getScheme());
        }

        public String scheme() {
            return base.getScheme();
        }

        public String host() {
            return base.getHost() != null ? base.getHost() : authorityHost(base.getRawAuthority());
        }

        public int port() {
            if (base.getPort() > 0) {
                return base.getPort();
            }
            return "https".equalsIgnoreCase(base.getScheme()) ? 443 : 80;
        }

        /** 供生成配置使用的字符串形式。 */
        public String url() {
            return base.toASCIIString();
        }
    }

    /**
     * 校验环境的 Base URL。
     *
     * @throws BizException 7004：协议不是 http/https、地址不合法，或非回环的 http 地址且未启用回环转发
     */
    public static Target validate(String baseUrl, boolean forwardEnabled) {
        URI uri = parse(baseUrl);
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!NAVIGABLE.contains(scheme)) {
            throw new BizException(ErrorCode.UI_TARGET_NOT_ALLOWED, "被测地址只支持 http/https: " + scheme);
        }
        if (uri.getRawUserInfo() != null) {
            throw new BizException(ErrorCode.UI_TARGET_NOT_ALLOWED, "被测地址不能带用户名或密码");
        }
        if (uri.getRawQuery() != null || uri.getRawFragment() != null) {
            throw new BizException(ErrorCode.UI_TARGET_NOT_ALLOWED, "被测地址不能带查询参数或锚点");
        }
        String host = uri.getHost() != null ? uri.getHost() : authorityHost(uri.getRawAuthority());
        if (host == null || host.isEmpty()) {
            throw new BizException(ErrorCode.UI_TARGET_NOT_ALLOWED, "被测地址缺少主机名");
        }
        boolean loopback = isLoopbackHost(host);
        if ("http".equals(scheme) && !loopback && !forwardEnabled) {
            throw new BizException(ErrorCode.UI_TARGET_NOT_ALLOWED,
                    "非回环的 http 被测地址需要启用回环转发（venus.ui.loopback-forward.enabled）");
        }
        return new Target(normalize(uri, scheme), loopback);
    }

    /**
     * 回环判定，与 e2e 的 isLoopbackHost 一致：localhost、*.localhost、::1、127.x.x.x（忽略末尾的根点）。
     * 拿不准的一律按“非回环”处理：多走一次转发没有副作用，判成回环而 e2e 不认则会直接失败。
     */
    public static boolean isLoopbackHost(String host) {
        if (host == null) {
            return false;
        }
        String h = host.toLowerCase(Locale.ROOT);
        if (h.endsWith(".")) {
            h = h.substring(0, h.length() - 1);
        }
        if (h.equals("localhost") || h.endsWith(".localhost")) {
            return true;
        }
        if (h.equals("::1") || h.equals("[::1]")) {
            return true;
        }
        return IPV4_LOOPBACK.matcher(h).matches();
    }

    /**
     * NAVIGATE 的地址校验：解析变量后必须是 http/https 绝对地址，或以 / 开头的相对路径。
     * 未定义的变量（保存时看不到环境变量）按“值未知”处理：从结构上去掉后再判断。
     *
     * @throws BizException INVALID_PARAM
     */
    public static void checkNavigationUrl(String value, Map<String, String> variables) {
        if (value == null || value.isBlank()) {
            throw new BizException(ErrorCode.INVALID_PARAM, "NAVIGATE 步骤必须填写地址");
        }
        String text = stripLeadingControls(dropTabNewlines(value.trim()));
        String lower = text.toLowerCase(Locale.ROOT);
        for (String refused : REFUSED_SCHEMES) {
            if (lower.startsWith(refused)) {
                throw new BizException(ErrorCode.INVALID_PARAM, "NAVIGATE 地址不允许使用协议 " + refused);
            }
        }
        String expanded = stripLeadingControls(expandVariables(text, variables));
        String expandedLower = expanded.toLowerCase(Locale.ROOT);
        if (expanded.isEmpty() || expandedLower.startsWith("http://") || expandedLower.startsWith("https://")
                || expanded.startsWith("/")) {
            return;
        }
        throw new BizException(ErrorCode.INVALID_PARAM,
                "NAVIGATE 地址必须是 http/https 绝对地址，或以 / 开头的相对路径: " + value);
    }

    /** 把 {{name}} 替换成变量值；未定义的变量替换为空串（仅用于结构性校验，不用于执行）。 */
    public static String expandVariables(String text, Map<String, String> variables) {
        if (text == null) {
            return "";
        }
        Matcher m = VAR_REF.matcher(text);
        if (!m.find()) {
            return text;
        }
        Map<String, String> vars = variables == null ? Map.of() : variables;
        StringBuilder sb = new StringBuilder();
        do {
            String value = vars.get(m.group(1));
            m.appendReplacement(sb, Matcher.quoteReplacement(value == null ? "" : value));
        } while (m.find());
        m.appendTail(sb);
        return sb.toString();
    }

    /** 文本里引用的变量名（去重，按出现顺序）。 */
    public static List<String> referencedVariables(String text) {
        List<String> names = new ArrayList<>();
        if (text == null) {
            return names;
        }
        Matcher m = VAR_REF.matcher(text);
        while (m.find()) {
            if (!names.contains(m.group(1))) {
                names.add(m.group(1));
            }
        }
        return names;
    }

    private static URI parse(String baseUrl) {
        if (baseUrl == null || baseUrl.isBlank()) {
            throw new BizException(ErrorCode.UI_TARGET_NOT_ALLOWED, "被测地址为空");
        }
        String text = baseUrl.trim();
        try {
            URI uri = new URI(text);
            if (!uri.isAbsolute() || uri.isOpaque() || uri.getRawAuthority() == null) {
                throw new URISyntaxException(text, "not a hierarchical absolute URL");
            }
            return uri;
        } catch (URISyntaxException e) {
            throw new BizException(ErrorCode.UI_TARGET_NOT_ALLOWED, "被测地址不是合法的 URL: " + text);
        }
    }

    /** 协议小写、路径去掉末尾斜杠；便于与相对路径直接拼接。 */
    private static URI normalize(URI uri, String scheme) {
        String path = uri.getRawPath() == null ? "" : uri.getRawPath();
        while (path.endsWith("/")) {
            path = path.substring(0, path.length() - 1);
        }
        try {
            return new URI(scheme + "://" + uri.getRawAuthority() + path);
        } catch (URISyntaxException e) {
            throw new BizException(ErrorCode.UI_TARGET_NOT_ALLOWED, "被测地址不是合法的 URL: " + uri);
        }
    }

    /** URI 解析器对带下划线等内网主机名取不到 host，退回到 authority 里冒号前的部分。 */
    private static String authorityHost(String authority) {
        if (authority == null) {
            return null;
        }
        if (authority.startsWith("[")) {
            int end = authority.indexOf(']');
            return end < 0 ? null : authority.substring(0, end + 1);
        }
        int colon = authority.indexOf(':');
        return colon < 0 ? authority : authority.substring(0, colon);
    }

    /** 浏览器解析 URL 时会丢弃其中的制表符与换行，“ja\\nvascript:”等于“javascript:”。 */
    private static String dropTabNewlines(String text) {
        return text.replace("\t", "").replace("\n", "").replace("\r", "");
    }

    /** 浏览器会忽略地址开头的空白与控制字符，校验前先去掉，防止“  javascript:”这类绕过。 */
    private static String stripLeadingControls(String text) {
        int i = 0;
        while (i < text.length()) {
            char c = text.charAt(i);
            if (c >= 0x20 && !Character.isWhitespace(c)) {
                break;
            }
            i++;
        }
        return text.substring(i);
    }
}
