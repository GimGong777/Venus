package io.venus.execution.engine;

import io.venus.common.error.BizException;
import io.venus.common.error.ErrorCode;
import io.venus.execution.config.ExecutionProperties;
import org.springframework.stereotype.Component;

import java.net.InetAddress;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/** 请求地址校验：仅 http/https；可选阻断私网/回环/链路本地地址（防 SSRF）。 */
@Component
public class UriValidator {

    private final boolean blockPrivateNetwork;

    /** Spring 用这个构造器；另一个只给单元测试直接 new。 */
    @org.springframework.beans.factory.annotation.Autowired
    public UriValidator(ExecutionProperties properties) {
        this.blockPrivateNetwork = properties.isBlockPrivateNetwork();
    }

    public UriValidator(boolean blockPrivateNetwork) {
        this.blockPrivateNetwork = blockPrivateNetwork;
    }

    /** 校验并转换为绝对地址；不合法抛 BizException(INVALID_PARAM)。 */
    public URI toHttpUri(String url) {
        URI uri;
        try {
            uri = new URI(escape(url));
        } catch (URISyntaxException e) {
            throw new BizException(ErrorCode.INVALID_PARAM, "URL 不合法: " + url);
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!"http".equals(scheme) && !"https".equals(scheme)) {
            throw new BizException(ErrorCode.INVALID_PARAM, "仅支持 http/https 地址: " + url);
        }
        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            throw new BizException(ErrorCode.INVALID_PARAM, "URL 缺少主机名: " + url);
        }
        if (blockPrivateNetwork) {
            InetAddress[] addresses;
            try {
                addresses = InetAddress.getAllByName(host);
            } catch (UnknownHostException e) {
                throw new BizException(ErrorCode.INVALID_PARAM, "域名无法解析: " + host);
            }
            for (InetAddress address : addresses) {
                if (isBlocked(address)) {
                    throw new BizException(ErrorCode.INVALID_PARAM, "目标地址属于私网或回环地址，已被阻断: " + host);
                }
            }
        }
        return uri;
    }

    static boolean isBlocked(InetAddress address) {
        return address.isLoopbackAddress()
                || address.isLinkLocalAddress()
                || address.isSiteLocalAddress()
                || address.isAnyLocalAddress();
    }

    /** URI 只接受 ASCII：空格与非 ASCII 字符先做百分号编码，已编码的 %XX 原样保留。 */
    static String escape(String url) {
        StringBuilder sb = new StringBuilder(url.length() + 16);
        for (int i = 0; i < url.length(); i++) {
            char c = url.charAt(i);
            if (c == ' ') {
                sb.append("%20");
            } else if (c < 0x80) {
                sb.append(c);
            } else {
                for (byte b : String.valueOf(c).getBytes(StandardCharsets.UTF_8)) {
                    sb.append('%').append(String.format("%02X", b & 0xFF));
                }
            }
        }
        return sb.toString();
    }
}
