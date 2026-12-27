package io.venus.common.util;

import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * 平台统一时钟。接口上的 LocalDateTime 按 spring.jackson.time-zone 输出带偏移的时间，
 * 所以落库的“当前时间”必须取同一时区，否则容器里 JVM 默认时区不是 Asia/Shanghai 时会相差数小时。
 */
public final class TimeUtils {

    private static volatile ZoneId zone = ZoneId.of("Asia/Shanghai");

    private TimeUtils() {
    }

    /** 由 JacksonConfig 在启动时按配置调用。 */
    public static void setTimeZone(ZoneId zoneId) {
        if (zoneId != null) {
            zone = zoneId;
        }
    }

    public static ZoneId zone() {
        return zone;
    }

    /** 平台时区下的当前时间。 */
    public static LocalDateTime now() {
        return LocalDateTime.now(zone);
    }
}
