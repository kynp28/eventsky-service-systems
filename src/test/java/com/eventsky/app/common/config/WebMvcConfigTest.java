package com.eventsky.app.common.config;

import com.eventsky.app.common.idempotency.IdempotencyInterceptor;
import com.eventsky.app.common.pagination.PageQueryArgumentResolver;
import org.junit.jupiter.api.Test;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class WebMvcConfigTest {

	private final IdempotencyInterceptor interceptor = mock(IdempotencyInterceptor.class);
	private final WebMvcConfig config = new WebMvcConfig(interceptor);

	static class ExposedRegistry extends InterceptorRegistry {

		List<Object> registered() {
			return getInterceptors();
		}
	}

	@Test
	void registerPageQueryArgumentResolver() {
		List<HandlerMethodArgumentResolver> resolverList = new ArrayList<>();

		config.addArgumentResolvers(resolverList);

		assertThat(resolverList).hasSize(1).hasOnlyElementsOfType(PageQueryArgumentResolver.class);
	}

	@Test
	void registerIdempotencyInterceptor() {
		ExposedRegistry registry = new ExposedRegistry();

		config.addInterceptors(registry);

		assertThat(registry.registered()).containsExactly(interceptor);
	}
}
