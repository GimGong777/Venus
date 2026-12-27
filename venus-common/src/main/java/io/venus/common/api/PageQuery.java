package io.venus.common.api;

/** 分页查询参数；page 从 1 开始，pageSize 上限 100。 */
public record PageQuery(int page, int pageSize, String keyword) {

    public static PageQuery of(Integer page, Integer pageSize, String keyword) {
        return of(page, pageSize, keyword, 100);
    }

    /** 页长上限可放宽的接口使用（如报告步骤一次取 200 条）。 */
    public static PageQuery of(Integer page, Integer pageSize, String keyword, int maxPageSize) {
        int p = page == null || page < 1 ? 1 : page;
        int s = pageSize == null || pageSize < 1 ? 20 : Math.min(pageSize, maxPageSize);
        String k = keyword == null || keyword.isBlank() ? null : keyword.trim();
        return new PageQuery(p, s, k);
    }

    public static PageQuery of(int page, int pageSize, String keyword) {
        return of(Integer.valueOf(page), Integer.valueOf(pageSize), keyword);
    }

    public long offset() {
        return (long) (page - 1) * pageSize;
    }

    public boolean hasKeyword() {
        return keyword != null;
    }
}
