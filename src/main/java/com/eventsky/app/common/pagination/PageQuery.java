package com.eventsky.app.common.pagination;

import com.eventsky.app.common.exception.BaseException;
import com.eventsky.app.common.response.ApiErrorDetail;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static com.eventsky.app.common.constants.ErrorCodeConstant.VALIDATION_ERROR;

/**
 * page is 1-based on the API and converted to Spring Data's 0-based index only in {@link #toPageable()}.
 */
public record PageQuery(int page, int size, Sort sort) {

	public static final int DEFAULT_PAGE = 1;
	public static final int DEFAULT_SIZE = 20;
	public static final int MAX_SIZE = 100;

	private static final int MAX_ECHO_LENGTH = 50;

	public Pageable toPageable() {
		return PageRequest.of(page - 1, size, sort);
	}

	/**
	 * Collects every invalid parameter before throwing, so the client fixes them in one round trip.
	 */
	public static PageQuery of(String pageText, String sizeText, List<String> sortTextList, Set<String> sortableSet,
			String defaultSortText) {
		List<ApiErrorDetail> detail = new ArrayList<>();
		int page = parseInt("page", pageText, DEFAULT_PAGE, 1, Integer.MAX_VALUE, detail);
		int size = parseInt("size", sizeText, DEFAULT_SIZE, 1, MAX_SIZE, detail);
		Sort sort = parseSort(sortTextList, sortableSet, defaultSortText, detail);
		if (!detail.isEmpty()) {
			throw new BaseException(HttpStatus.BAD_REQUEST, VALIDATION_ERROR, "Validation failed", detail);
		}
		return new PageQuery(page, size, sort);
	}

	private static int parseInt(String field, String text, int defaultValue, int min, int max, List<ApiErrorDetail> detail) {
		if (text == null || text.isBlank()) {
			return defaultValue;
		}
		try {
			int value = Integer.parseInt(text.trim());
			if (value >= min && value <= max) {
				return value;
			}
			String issue = max == Integer.MAX_VALUE ? "must be at least " + min : "must be between " + min + " and " + max;
			detail.add(new ApiErrorDetail(field, issue));
		} catch (NumberFormatException ex) {
			detail.add(new ApiErrorDetail(field, "must be an integer"));
		}
		return defaultValue;
	}

	private static Sort parseSort(List<String> sortTextList, Set<String> sortableSet, String defaultSortText,
			List<ApiErrorDetail> detail) {
		List<String> requestedList = sortTextList == null ? List.of() : sortTextList;
		Set<String> allowedSet = sortableSet == null ? Set.of() : sortableSet;
		String defaultText = defaultSortText == null ? "" : defaultSortText;
		List<String> sourceList = !requestedList.isEmpty() ? requestedList
				: defaultText.isBlank() ? List.of() : List.of(defaultText);
		List<Sort.Order> orderList = new ArrayList<>();
		for (String text : sourceList) {
			String[] part = text.split(",", -1);
			String field = part[0].trim();
			if (!allowedSet.contains(field)) {
				detail.add(new ApiErrorDetail("sort", "unsupported sort field: " + shorten(field)));
			} else if (part.length > 2 || (part.length == 2 && !isDirection(part[1]))) {
				detail.add(new ApiErrorDetail("sort", "direction must be asc or desc: " + shorten(text)));
			} else {
				Sort.Direction direction = part.length == 2 && part[1].trim().equalsIgnoreCase("desc")
						? Sort.Direction.DESC : Sort.Direction.ASC;
				orderList.add(new Sort.Order(direction, field));
			}
		}
		return Sort.by(orderList);
	}

	/**
	 * Client input is echoed back in the error, so cap its length to keep the response and log line small.
	 */
	private static String shorten(String text) {
		return text.length() > MAX_ECHO_LENGTH ? text.substring(0, MAX_ECHO_LENGTH) + "..." : text;
	}

	private static boolean isDirection(String text) {
		String direction = text.trim();
		return direction.equalsIgnoreCase("asc") || direction.equalsIgnoreCase("desc");
	}
}
