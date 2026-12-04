package com.jobflow.common.web;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PageResponseTest {

    @Test
    void calculatesTotalPages() {
        PageResponse<String> page = PageResponse.of(List.of("a", "b"), 1, 20, 42);

        assertThat(page.items()).containsExactly("a", "b");
        assertThat(page.page()).isEqualTo(1);
        assertThat(page.pageSize()).isEqualTo(20);
        assertThat(page.total()).isEqualTo(42);
        assertThat(page.totalPages()).isEqualTo(3);
    }
}
