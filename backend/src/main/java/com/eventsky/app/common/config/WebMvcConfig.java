package com.eventsky.app.common.config;

import com.eventsky.app.common.idempotency.IdempotencyInterceptor;
import com.eventsky.app.common.pagination.PageQueryArgumentResolver;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.List;

@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

	private final IdempotencyInterceptor idempotencyInterceptor;

	public WebMvcConfig(IdempotencyInterceptor idempotencyInterceptor) {
		this.idempotencyInterceptor = idempotencyInterceptor;
	}

	@Override
	public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolverList) {
		resolverList.add(new PageQueryArgumentResolver());
	}

	@Override
	public void addInterceptors(InterceptorRegistry registry) {
		registry.addInterceptor(idempotencyInterceptor);
	}
}
