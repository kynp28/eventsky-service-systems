package com.eventsky.app.common.pagination;

import org.springframework.core.MethodParameter;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

import java.util.Arrays;
import java.util.List;
import java.util.Set;

/**
 * Reads the raw query parameters because Spring's own conversion would split "sort=startAt,desc" on the comma.
 */
public class PageQueryArgumentResolver implements HandlerMethodArgumentResolver {

	@Override
	public boolean supportsParameter(MethodParameter parameter) {
		return PageQuery.class.equals(parameter.getParameterType());
	}

	@Override
	public Object resolveArgument(MethodParameter parameter, ModelAndViewContainer container, NativeWebRequest request,
			WebDataBinderFactory binderFactory) {
		PageParam rule = parameter.getParameterAnnotation(PageParam.class);
		Set<String> sortableSet = rule == null ? Set.of() : Set.copyOf(Arrays.asList(rule.sortable()));
		String defaultSort = rule == null ? "" : rule.defaultSort();
		String[] sortArray = request.getParameterValues("sort");
		List<String> sortTextList = sortArray == null ? List.of() : List.of(sortArray);
		return PageQuery.of(request.getParameter("page"), request.getParameter("size"), sortTextList, sortableSet, defaultSort);
	}
}
