package io.venus.common.api;

import java.util.List;

/** 分页响应。 */
public record PageResult<T>(List<T> list, long total, long page, long pageSize) {

    public static <T> PageResult<T> of(List<T> list, long total, PageQuery q) {
        return new PageResult<>(list, total, q.page(), q.pageSize());
    }

    public static <T> PageResult<T> empty(PageQuery q) {
        return new PageResult<>(List.of(), 0, q.page(), q.pageSize());
    }

    /** 实体分页转 DTO 分页。 */
    public <R> PageResult<R> map(java.util.function.Function<T, R> mapper) {
        return new PageResult<>(list.stream().map(mapper).toList(), total, page, pageSize);
    }
}
