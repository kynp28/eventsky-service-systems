package com.eventsky.app.common.pagination;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PageResponseTest {

	@Test
	void convertZeroBasedPageToOneBasedPage() {
		PageResponse<String> response = PageResponse.of(new PageImpl<>(List.of("a", "b"), PageRequest.of(1, 2), 5));

		assertThat(response.items()).containsExactly("a", "b");
		assertThat(response.page()).isEqualTo(2);
		assertThat(response.size()).isEqualTo(2);
		assertThat(response.total()).isEqualTo(5);
		assertThat(response.totalPages()).isEqualTo(3);
	}

	@Test
	void reportZeroTotalForEmptyResult() {
		PageResponse<String> response = PageResponse.of(new PageImpl<String>(List.of(), PageRequest.of(0, 20), 0));

		assertThat(response.items()).isEmpty();
		assertThat(response.page()).isEqualTo(1);
		assertThat(response.size()).isEqualTo(20);
		assertThat(response.total()).isZero();
		assertThat(response.totalPages()).isZero();
	}

	@Test
	void mapEachItemWhenAMapperIsGiven() {
		PageResponse<Integer> response = PageResponse.of(new PageImpl<>(List.of("a", "bb"), PageRequest.of(0, 2), 2), String::length);

		assertThat(response.items()).containsExactly(1, 2);
	}
}
