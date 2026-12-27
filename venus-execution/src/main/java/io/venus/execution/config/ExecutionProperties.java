package io.venus.execution.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/** venus.execution.*，默认值与 application.yml 一致。 */
@Data
@ConfigurationProperties(prefix = "venus.execution")
public class ExecutionProperties {

    /** 连接超时。 */
    private Duration connectTimeout = Duration.ofSeconds(5);
    /** 接口未配置超时时的请求超时。 */
    private Duration requestTimeout = Duration.ofSeconds(30);
    /** 单个请求允许的最大超时。 */
    private Duration maxTimeout = Duration.ofSeconds(120);
    /** 响应读取上限，超出判失败。 */
    private long maxResponseBytes = 1048576L;
    /** 报告里请求体/响应体的入库截断长度。 */
    private int maxStoreBytes = 65536;
    private int maxItemsPerTask = 500;
    private int maxStepsPerScenario = 100;
    private int retentionDays = 30;
    /** 阻断私网/回环/链路本地地址（防 SSRF）。 */
    private boolean blockPrivateNetwork = false;
}
