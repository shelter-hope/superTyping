package com.typinggame.common.admin;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 后台查询条件契约：空值/空白条件被忽略、关联路径逐段解析、
 * 区间条件按开闭边界分别生成，全部条件合并为一个 AND。
 */
@SuppressWarnings({"unchecked", "rawtypes"})
class AdminFilterTest {

    @Test
    void emptyFilterStillProducesAndPredicate() {
        Root<Object> root = mock(Root.class);
        CriteriaBuilder cb = mock(CriteriaBuilder.class);
        Predicate and = mock(Predicate.class);
        when(cb.and(any(Predicate[].class))).thenReturn(and);

        AdminFilter<Object> filter = AdminFilter.of(Object.class);

        assertThat(filter.size()).isZero();
        assertThat(filter.toPredicate(root, mock(CriteriaQuery.class), cb)).isSameAs(and);
    }

    @Test
    void nullAndBlankConditionsAreIgnored() {
        Root<Object> root = mock(Root.class);
        CriteriaBuilder cb = mock(CriteriaBuilder.class);
        Predicate and = mock(Predicate.class);
        when(cb.and(any(Predicate[].class))).thenReturn(and);

        AdminFilter<Object> filter = AdminFilter.of(Object.class)
                .eq("userId", null)
                .eq("keyword", "   ")
                .like("nickname", null)
                .like("username", "  ");

        assertThat(filter.size()).isZero();
        filter.toPredicate(root, mock(CriteriaQuery.class), cb);
        verify(root, times(0)).get(anyString());
    }

    @Test
    void eqResolvesNestedPathAndLikeNormalizesPattern() {
        Root<Object> root = mock(Root.class);
        CriteriaBuilder cb = mock(CriteriaBuilder.class);
        Path<Object> user = mock(Path.class);
        Path<Object> userId = mock(Path.class);
        Path<Object> name = mock(Path.class);
        Expression<String> nameAsString = mock(Expression.class);
        Expression<String> lowered = mock(Expression.class);
        Predicate eq = mock(Predicate.class);
        Predicate like = mock(Predicate.class);
        Predicate and = mock(Predicate.class);
        when(root.get("user")).thenReturn((Path) user);
        when(user.get("userId")).thenReturn((Path) userId);
        when(root.get("name")).thenReturn((Path) name);
        when(name.as(String.class)).thenReturn(nameAsString);
        when(cb.lower(nameAsString)).thenReturn(lowered);
        when(cb.equal(userId, 7)).thenReturn(eq);
        when(cb.like(lowered, "%abc%")).thenReturn(like);
        when(cb.and(any(Predicate[].class))).thenReturn(and);

        AdminFilter<Object> filter = AdminFilter.of(Object.class)
                .eq("user.userId", 7)
                .like("name", " ABC ");

        assertThat(filter.size()).isEqualTo(2);
        assertThat(filter.toPredicate(root, mock(CriteriaQuery.class), cb)).isSameAs(and);
        verify(root).get("user");
        verify(user).get("userId");
        verify(cb).equal(userId, 7);
        verify(cb).like(lowered, "%abc%");
    }

    @Test
    void betweenAddsInclusiveLowerAndExclusiveUpperOnlyWhenPresent() {
        Root<Object> root = mock(Root.class);
        CriteriaBuilder cb = mock(CriteriaBuilder.class);
        Path<Object> score = mock(Path.class);
        Path<Object> createdAt = mock(Path.class);
        Predicate ge = mock(Predicate.class);
        Predicate lt = mock(Predicate.class);
        Predicate and = mock(Predicate.class);
        when(root.get("score")).thenReturn((Path) score);
        when(root.get("createdAt")).thenReturn((Path) createdAt);
        // CriteriaBuilder 同时存在 (Expression, Expression) 与 (Expression, Y) 重载，显式指定类型消除歧义
        when(cb.greaterThanOrEqualTo(any(Expression.class), any(Comparable.class))).thenReturn(ge);
        when(cb.lessThan(any(Expression.class), any(Comparable.class))).thenReturn(lt);
        when(cb.and(any(Predicate[].class))).thenReturn(and);

        AdminFilter<Object> filter = AdminFilter.of(Object.class)
                .between("score", 1, 10)
                .between("createdAt", null, java.time.LocalDateTime.of(2026, 12, 1, 0, 0));

        assertThat(filter.size()).isEqualTo(3);
        filter.toPredicate(root, mock(CriteriaQuery.class), cb);
        verify(cb).greaterThanOrEqualTo(any(Expression.class), any(Comparable.class));
        verify(cb, times(2)).lessThan(any(Expression.class), any(Comparable.class));
    }
}
