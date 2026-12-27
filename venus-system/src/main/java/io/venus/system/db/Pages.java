package io.venus.system.db;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.venus.common.api.PageQuery;
import io.venus.common.api.PageResult;

/**
 * 分页查询：交给 MyBatis-Plus 的 PaginationInnerInterceptor（见 MybatisPlusConfig），
 * 由插件生成 count 与 LIMIT，不再手写 SQL 片段。
 */
public final class Pages {

    private Pages() {
    }

    /** wrapper 需已设置好过滤与排序；分页参数由插件处理。 */
    public static <E> PageResult<E> of(BaseMapper<E> mapper, LambdaQueryWrapper<E> wrapper, PageQuery query) {
        Page<E> page = new Page<>(query.page(), query.pageSize());
        Page<E> result = mapper.selectPage(page, wrapper);
        return PageResult.of(result.getRecords(), result.getTotal(), query);
    }
}
