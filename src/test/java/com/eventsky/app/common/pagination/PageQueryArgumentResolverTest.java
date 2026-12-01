package com.eventsky.app.common.pagination;

import com.eventsky.app.common.exception.BaseException;
import com.eventsky.app.common.response.ApiErrorDetail;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.data.domain.Sort;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.ServletWebRequest;

import java.lang.reflect.Method;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PageQueryArgumentResolverTest {

	private final PageQueryArgumentResolver resolver = new PageQueryArgumentResolver();

	@SuppressWarnings("unused")
	static class Fixture {

		void withRule(@PageParam(sortable = {"startAt", "title"}, defaultSort = "startAt,desc") PageQuery query) {
		}

		void withoutRule(PageQuery query) {
		}

		void notPageQuery(String text) {
		}
	}

	private static MethodParameter parameterOf(String methodName, Class<?> type) throws NoSuchMethodException {
		Method method = Fixture.class.getDeclaredMethod(methodName, type);
		return new MethodParameter(method, 0);
	}

	private PageQuery resolve(String methodName, MockHttpServletRequest request) throws Exception {
		return (PageQuery) resolver.resolveArgument(parameterOf(methodName, PageQuery.class), null, new ServletWebRequest(request), null);
	}

	@Test
	void supportOnlyPageQueryParameter() throws Exception {
		assertThat(resolver.supportsParameter(parameterOf("withRule", PageQuery.class))).isTrue();
		assertThat(resolver.supportsParameter(parameterOf("notPageQuery", String.class))).isFalse();
	}

	@Test
	void readPageSizeAndEveryRepeatedSortParameter() throws Exception {
		MockHttpServletRequest request = new MockHttpServletRequest();
		request.setParameter("page", "2");
		request.setParameter("size", "10");
		request.addParameter("sort", "title,asc", "startAt,desc");

		PageQuery query = resolve("withRule", request);

		assertThat(query.page()).isEqualTo(2);
		assertThat(query.size()).isEqualTo(10);
		assertThat(query.sort().toList()).containsExactly(Sort.Order.asc("title"), Sort.Order.desc("startAt"));
	}

	@Test
	void keepCommaInsideSortValueInsteadOfSplittingIt() throws Exception {
		MockHttpServletRequest request = new MockHttpServletRequest();
		request.setParameter("sort", "startAt,desc");

		assertThat(resolve("withRule", request).sort().toList()).containsExactly(Sort.Order.desc("startAt"));
	}

	@Test
	void applyDefaultSortFromAnnotationWhenNoSortParameter() throws Exception {
		PageQuery query = resolve("withRule", new MockHttpServletRequest());

		assertThat(query.sort().toList()).containsExactly(Sort.Order.desc("startAt"));
	}

	@Test
	void rejectSortWhenParameterHasNoPageParamRule() {
		MockHttpServletRequest request = new MockHttpServletRequest();
		request.setParameter("sort", "title");

		assertThatThrownBy(() -> resolve("withoutRule", request))
				.isInstanceOfSatisfying(BaseException.class, ex -> {
					assertThat(ex.getCode()).isEqualTo("VALIDATION_ERROR");
					assertThat(ex.getDetail()).containsExactly(new ApiErrorDetail("sort", "unsupported sort field: title"));
				});
	}

	@Test
	void useDefaultPageAndSizeWhenParameterAbsent() throws Exception {
		PageQuery query = resolve("withoutRule", new MockHttpServletRequest());

		assertThat(query.page()).isEqualTo(1);
		assertThat(query.size()).isEqualTo(20);
		assertThat(query.sort().isUnsorted()).isTrue();
	}
}
