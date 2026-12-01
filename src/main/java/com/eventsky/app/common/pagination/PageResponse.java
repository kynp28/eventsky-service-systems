package com.eventsky.app.common.pagination;

import com.eventsky.app.common.response.ApiMeta;
import com.eventsky.app.common.response.ApiResponse;
import org.springframework.data.domain.Page;

import java.util.List;

public final class PageResponse {

	private PageResponse() {
	}

	public static <T> ApiResponse<List<T>> of(Page<T> page) {
		return ApiResponse.ok(page.getContent(),
				new ApiMeta(page.getNumber() + 1, page.getSize(), page.getTotalElements(), page.getTotalPages()));
	}
}
