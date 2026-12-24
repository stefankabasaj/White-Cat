package com.whitecat.os.common;

import java.util.Map;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/** Bounds page size and restricts sorting to supported entity properties. */
public final class Paging {

    public static final int MAX_PAGE_SIZE = 100;

    private Paging() {
    }

    /**
     * @param allowedSorts maps the public sort key (query param) to the entity property
     */
    public static Pageable pageable(int page, int size, String sort, String dir,
                                    Map<String, String> allowedSorts, String defaultProperty,
                                    Sort.Direction defaultDirection) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        String property = sort == null ? defaultProperty : allowedSorts.getOrDefault(sort, defaultProperty);
        Sort.Direction direction = defaultDirection;
        if ("asc".equalsIgnoreCase(dir)) {
            direction = Sort.Direction.ASC;
        } else if ("desc".equalsIgnoreCase(dir)) {
            direction = Sort.Direction.DESC;
        }
        // Use the record ID to break ties between equal sort values.
        return PageRequest.of(safePage, safeSize, Sort.by(direction, property).and(Sort.by(Sort.Direction.ASC, "id")));
    }
}
