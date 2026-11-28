package com.rebuild.phoebe.domain.repository;

import com.rebuild.phoebe.common.PageResult;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

/** 分页参数换算：接口沿用 1 起始页码，Spring Data 为 0 起始。 */
public final class Pages {
    private Pages() {
    }

    public static PageRequest of(int pageNo, int size, Sort sort) {
        return PageRequest.of(Math.max(pageNo, 1) - 1, Math.max(size, 1), sort);
    }

    public static PageRequest idDesc(int pageNo, int size) {
        return of(pageNo, size, Sort.by(Sort.Direction.DESC, "id"));
    }

    public static <T> PageResult<T> result(Page<T> page) {
        return new PageResult<>(page.getTotalElements(), page.getContent());
    }
}
