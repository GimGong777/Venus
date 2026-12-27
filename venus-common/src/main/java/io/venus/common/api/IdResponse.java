package io.venus.common.api;

/** 创建类接口的返回：只带新资源 ID。 */
public record IdResponse(String id) {

    public static IdResponse of(String id) {
        return new IdResponse(id);
    }
}
