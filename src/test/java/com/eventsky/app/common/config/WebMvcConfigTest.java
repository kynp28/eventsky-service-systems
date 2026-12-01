package com.eventsky.app.common.config;

import com.eventsky.app.common.pagination.PageQueryArgumentResolver;
import org.junit.jupiter.api.Test;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class WebMvcConfigTest {

	@Test
	void registerPageQueryArgumentResolver() {
		List<HandlerMethodArgumentResolver> resolverList = new ArrayList<>();

		new WebMvcConfig().addArgumentResolvers(resolverList);

		assertThat(resolverList).hasSize(1).hasOnlyElementsOfType(PageQueryArgumentResolver.class);
	}
}
