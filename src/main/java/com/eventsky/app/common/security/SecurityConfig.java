package com.eventsky.app.common.security;

import com.eventsky.app.common.idempotency.IdempotencyFilter;
import com.eventsky.app.common.ratelimit.RateLimitFilter;
import com.eventsky.app.common.ratelimit.RateLimitProperty;
import com.eventsky.app.common.ratelimit.RateLimiter;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

/**
 * Baseline security. JWT filter and RBAC are added when the auth module is implemented.
 */
@Configuration
@EnableConfigurationProperties(RateLimitProperty.class)
public class SecurityConfig {

	/**
	 * The rate limit filter sits right after the anonymous filter: by then the logged-in user is known (a JWT filter added
	 * before it will have set it), and it still runs before the authorization check, so rejected 401 and 403 requests count too.
	 * The idempotency filter comes after the authorization check, so only an allowed, authorized request has its body buffered.
	 */
	@Bean
	SecurityFilterChain filterChain(HttpSecurity http, RateLimiter rateLimiter, RateLimitProperty rateLimitProperty,
			@Qualifier("handlerExceptionResolver") HandlerExceptionResolver exceptionResolver) throws Exception {
		http
				.csrf(AbstractHttpConfigurer::disable)
				.cors(Customizer.withDefaults())
				.sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				.addFilterAfter(new RateLimitFilter(rateLimiter, rateLimitProperty, exceptionResolver), AnonymousAuthenticationFilter.class)
				.addFilterAfter(new IdempotencyFilter(), AuthorizationFilter.class)
				.authorizeHttpRequests(a -> a
						.requestMatchers("/actuator/health/**", "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
						.requestMatchers("/api/v1/auth/**").permitAll()
						.anyRequest().authenticated());
		return http.build();
	}

	@Bean
	PasswordEncoder passwordEncoder() {
		return new BCryptPasswordEncoder();
	}
}
