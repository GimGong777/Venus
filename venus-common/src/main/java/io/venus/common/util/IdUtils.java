package io.venus.common.util;

import java.util.UUID;

/** ID 生成：主键统一用 36 位 UUID 字符串（带连字符），对应 varchar(36)。 */
public final class IdUtils {

    private IdUtils() {
    }

    public static String uuid() {
        return UUID.randomUUID().toString();
    }
}
