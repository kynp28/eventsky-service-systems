package com.eventsky.app.common.pagination;

import com.eventsky.app.common.response.ApiMeta;
import com.eventsky.app.common.response.ApiResponse;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PageResponseTest {

	@Test
	void convertZeroBasedPageToOneBasedMeta() {
		ApiResponse<List<String>> response = PageResponse.of(new PageImpl<>(List.of("a", "b"), PageRequest.of(1, 2), 5));

		assertThat(response.success()).isTrue();
		assertThat(response.data()).containsExactly("a", "b");
		assertThat(response.meta()).isEqualTo(new ApiMeta(2, 2, 5, 3));
	}

	@Test
	void reportZeroTotalForEmptyResult() {
		ApiResponse<List<String>> response = PageResponse.of(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));

		assertThat(response.data()).isEmpty();
		assertThat(response.meta()).isEqualTo(new ApiMeta(1, 20, 0, 0));
	}
}
