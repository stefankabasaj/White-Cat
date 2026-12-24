package com.whitecat.os.common;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import static org.assertj.core.api.Assertions.assertThat;

class PagingTest {

    private static final Map<String, String> SORTS = Map.of("name", "name");

    @Test
    void boundsPageAndSizeAndUsesSafeSortFallback() {
        Pageable page = Paging.pageable(-3, 1000, "unknown.field", null,
                SORTS, "createdAt", Sort.Direction.DESC);

        assertThat(page.getPageNumber()).isZero();
        assertThat(page.getPageSize()).isEqualTo(Paging.MAX_PAGE_SIZE);
        assertThat(page.getSort()).isEqualTo(
                Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.ASC, "id")));
    }

    @Test
    void acceptsAllowedSortAndClampsZeroSize() {
        Pageable page = Paging.pageable(2, 0, "name", "asc",
                SORTS, "createdAt", Sort.Direction.DESC);

        assertThat(page.getPageNumber()).isEqualTo(2);
        assertThat(page.getPageSize()).isEqualTo(1);
        assertThat(page.getSort()).isEqualTo(Sort.by("name", "id"));
    }
}
