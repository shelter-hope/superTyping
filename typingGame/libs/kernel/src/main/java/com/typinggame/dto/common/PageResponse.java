package com.typinggame.dto.common;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.domain.Page;

import java.util.List;
import java.util.function.Function;

/**
 * 跨服务统一分页响应契约：items 为当前页数据，total 为过滤后总数，page 从 1 开始，pageSize 为请求页大小。
 * 新增公开分页接口必须复用本类；管理端为兼容旧前端允许保留命名列表键（users/records/logs），但不得再新增自定义分页字段。
 *
 * @param <T> 当前页元素类型
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PageResponse<T> {

    private List<T> items;

    private long total;

    private int page;

    private int pageSize;

    /** 从 Spring Data 分页结果直接转换，页码统一转为 1 基。 */
    public static <T> PageResponse<T> of(Page<T> page) {
        return of(page.getContent(), page.getTotalElements(), page.getNumber() + 1, page.getSize());
    }

    /** 从 Spring Data 分页结果转换并映射元素类型。 */
    public static <S, T> PageResponse<T> of(Page<S> page, Function<S, T> mapper) {
        List<T> items = page.getContent().stream().map(mapper).toList();
        return of(items, page.getTotalElements(), page.getNumber() + 1, page.getSize());
    }

    /** 非 Spring Data 来源（内存分页或跨服务拼装）使用显式参数。 */
    public static <T> PageResponse<T> of(List<T> items, long total, int page, int pageSize) {
        return new PageResponse<>(items, total, page, pageSize);
    }
}
