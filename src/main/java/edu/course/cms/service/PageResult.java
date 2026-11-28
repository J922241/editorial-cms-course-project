package edu.course.cms.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import java.util.List;
import java.util.Set;

import static edu.course.cms.service.Rules.require;
import static org.springframework.http.HttpStatus.BAD_REQUEST;

public record PageResult<T>(List<T> records, long total, long page, long size) {
    public static <T> PageResult<T> of(IPage<T> page) {
        return new PageResult<>(page.getRecords(), page.getTotal(), page.getCurrent(), page.getSize());
    }

    static void validate(int page, int size) {
        require(page >= 1 && size >= 1 && size <= 100, BAD_REQUEST, "分页参数越界");
    }

    static String filter(String raw, int limit) {
        String value = raw == null ? "" : raw.strip();
        require(value.length() <= limit, BAD_REQUEST, "筛选内容过长");
        return value;
    }

    static String choice(String value, Set<String> allowed) {
        require(allowed.contains(value), BAD_REQUEST, "筛选值不在允许范围");
        return value;
    }
}
