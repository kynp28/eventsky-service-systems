package com.eventsky.app.common.pagination;

import org.springframework.data.domain.Page;

import java.util.List;
import java.util.function.Function;

/** One page of data; page starts at 1. */
public record PageResponse<T>(List<T> items, int page, int size, long total, int totalPages) {

	public static <T> PageResponse<T> of(Page<T> page) {
		return of(page, Function.identity());
	}

	public static <E, T> PageResponse<T> of(Page<E> page, Function<E, T> mapper) {
		List<T> itemList = page.getContent().stream().map(mapper).toList();
		return new PageResponse<>(itemList, page.getNumber() + 1, page.getSize(), page.getTotalElements(), page.getTotalPages());
	}
}
