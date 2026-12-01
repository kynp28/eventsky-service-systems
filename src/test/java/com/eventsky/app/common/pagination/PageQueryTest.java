package com.eventsky.app.common.pagination;

import com.eventsky.app.common.exception.BaseException;
import com.eventsky.app.common.response.ApiErrorDetail;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PageQueryTest {

	private static final Set<String> SORTABLE = Set.of("startAt", "title");

	private static PageQuery parse(String page, String size, List<String> sort, String defaultSort) {
		return PageQuery.of(page, size, sort, SORTABLE, defaultSort);
	}

	private static void assertRejected(Runnable call, ApiErrorDetail... expectedDetail) {
		assertThatThrownBy(call::run)
				.isInstanceOfSatisfying(BaseException.class, ex -> {
					assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
					assertThat(ex.getCode()).isEqualTo("VALIDATION_ERROR");
					assertThat(ex.getDetail()).containsExactly(expectedDetail);
				});
	}

	@Test
	void useDefaultWhenParameterMissing() {
		PageQuery query = parse(null, null, List.of(), "");

		assertThat(query.page()).isEqualTo(1);
		assertThat(query.size()).isEqualTo(20);
		assertThat(query.sort().isUnsorted()).isTrue();
	}

	@Test
	void convertOneBasedPageToZeroBasedPageable() {
		Pageable pageable = parse("3", "50", List.of(), "").toPageable();

		assertThat(pageable.getPageNumber()).isEqualTo(2);
		assertThat(pageable.getPageSize()).isEqualTo(50);
	}

	@Test
	void acceptSizeAtBothBoundary() {
		assertThat(parse("1", "1", List.of(), "").size()).isEqualTo(1);
		assertThat(parse("1", "100", List.of(), "").size()).isEqualTo(100);
	}

	@Test
	void rejectSizeAboveMaxWithValidationError() {
		assertRejected(() -> parse("1", "101", List.of(), ""), new ApiErrorDetail("size", "must be between 1 and 100"));
	}

	@Test
	void rejectSizeBelowOne() {
		assertRejected(() -> parse("1", "0", List.of(), ""), new ApiErrorDetail("size", "must be between 1 and 100"));
	}

	@Test
	void rejectPageBelowOne() {
		assertRejected(() -> parse("0", "20", List.of(), ""), new ApiErrorDetail("page", "must be at least 1"));
	}

	@Test
	void rejectNonIntegerAndOverflowValue() {
		assertRejected(() -> parse("abc", null, List.of(), ""), new ApiErrorDetail("page", "must be an integer"));
		assertRejected(() -> parse(null, "99999999999", List.of(), ""), new ApiErrorDetail("size", "must be an integer"));
	}

	@Test
	void parseSortWithDirectionAndDefaultToAscending() {
		Sort sort = parse(null, null, List.of("startAt,desc", "title"), "").sort();

		assertThat(sort.toList()).containsExactly(Sort.Order.desc("startAt"), Sort.Order.asc("title"));
	}

	@Test
	void acceptDirectionInAnyCase() {
		assertThat(parse(null, null, List.of("title,DESC"), "").sort().toList()).containsExactly(Sort.Order.desc("title"));
	}

	@Test
	void rejectSortFieldOutsideWhitelist() {
		assertRejected(() -> parse(null, null, List.of("password"), ""),
				new ApiErrorDetail("sort", "unsupported sort field: password"));
	}

	@Test
	void rejectAnySortFieldWhenNothingIsSortable() {
		assertRejected(() -> PageQuery.of(null, null, List.of("title"), Set.of(), ""),
				new ApiErrorDetail("sort", "unsupported sort field: title"));
	}

	@Test
	void treatNullInputAsMissing() {
		PageQuery query = PageQuery.of(null, null, null, null, null);

		assertThat(query.page()).isEqualTo(1);
		assertThat(query.size()).isEqualTo(20);
		assertThat(query.sort().isUnsorted()).isTrue();
	}

	@Test
	void cutLongClientInputInErrorMessage() {
		String longField = "x".repeat(200);

		assertRejected(() -> parse(null, null, List.of(longField), ""),
				new ApiErrorDetail("sort", "unsupported sort field: " + "x".repeat(50) + "..."));
		assertRejected(() -> parse(null, null, List.of("title," + "y".repeat(200)), ""),
				new ApiErrorDetail("sort", "direction must be asc or desc: title," + "y".repeat(44) + "..."));
	}

	@Test
	void rejectInvalidDirection() {
		assertRejected(() -> parse(null, null, List.of("title,up"), ""),
				new ApiErrorDetail("sort", "direction must be asc or desc: title,up"));
		assertRejected(() -> parse(null, null, List.of("title,asc,desc"), ""),
				new ApiErrorDetail("sort", "direction must be asc or desc: title,asc,desc"));
	}

	@Test
	void applyDefaultSortOnlyWhenClientSendNoSort() {
		assertThat(parse(null, null, List.of(), "startAt,desc").sort().toList()).containsExactly(Sort.Order.desc("startAt"));
		assertThat(parse(null, null, List.of("title"), "startAt,desc").sort().toList()).containsExactly(Sort.Order.asc("title"));
	}

	@Test
	void collectEveryInvalidParameterInOneException() {
		assertRejected(() -> parse("0", "101", List.of("password"), ""),
				new ApiErrorDetail("page", "must be at least 1"),
				new ApiErrorDetail("size", "must be between 1 and 100"),
				new ApiErrorDetail("sort", "unsupported sort field: password"));
	}
}
