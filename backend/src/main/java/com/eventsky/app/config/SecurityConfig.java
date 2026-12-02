package com.eventsky.app.config;

import com.eventsky.app.common.constant.IdempotencyConstant;
import com.eventsky.app.common.constant.TraceConstant;
import com.eventsky.app.common.idempotency.IdempotencyFilter;
import com.eventsky.app.common.ratelimit.RateLimitFilter;
import com.eventsky.app.common.ratelimit.RateLimitProperty;
import com.eventsky.app.common.ratelimit.RateLimiter;
import com.eventsky.app.common.security.CorsProperty;
import com.eventsky.app.common.security.WebhookProperty;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.servlet.HandlerExceptionResolver;

import java.util.List;

/**
 * Baseline security: stateless, bearer-token (JWT) authentication, role checks with PreAuthorize, CORS, rate limit and idempotency filters.
 */
@Configuration
@EnableConfigurationProperties({RateLimitProperty.class, CorsProperty.class, WebhookProperty.class})
@EnableMethodSecurity
public class SecurityConfig {

	private static final long CORS_MAX_AGE_SECOND = 3600;
	private static final String AUTH_PATH = "/api/v1/auth/";
	private static final String LOGOUT_PATH = "/api/v1/auth/logout";

	/**
	 * The rate limit filter sits right after the anonymous filter: by then the logged-in user is known (a JWT filter added
	 * before it will have set it), and it still runs before the authorization check, so rejected 401 and 403 requests count too.
	 * The idempotency filter comes after the authorization check, so only an allowed, authorized request has its body buffered.
	 */
	@Bean
	SecurityFilterChain filterChain(HttpSecurity http, RateLimiter rateLimiter, RateLimitProperty rateLimitProperty,
			@Qualifier("handlerExceptionResolver") HandlerExceptionResolver exceptionResolver,
			ApiAuthenticationEntryPoint authenticationEntryPoint, ApiAccessDeniedHandler accessDeniedHandler,
			JwtDecoder jwtDecoder, JwtAuthenticationConverter jwtAuthenticationConverter) throws Exception {
		http
				.csrf(AbstractHttpConfigurer::disable)
				.cors(Customizer.withDefaults())
				.sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				.exceptionHandling(e -> e.authenticationEntryPoint(authenticationEntryPoint).accessDeniedHandler(accessDeniedHandler))
				.oauth2ResourceServer(o -> o
						.bearerTokenResolver(bearerTokenResolver())
						.jwt(j -> j.decoder(jwtDecoder).jwtAuthenticationConverter(jwtAuthenticationConverter))
						.authenticationEntryPoint(authenticationEntryPoint)
						.accessDeniedHandler(accessDeniedHandler))
				.addFilterAfter(new RateLimitFilter(rateLimiter, rateLimitProperty, exceptionResolver), AnonymousAuthenticationFilter.class)
				.addFilterAfter(new IdempotencyFilter(), AuthorizationFilter.class)
				.authorizeHttpRequests(a -> a
						.requestMatchers("/actuator/health/**", "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
						.requestMatchers("/api/v1/auth/logout").authenticated()
						.requestMatchers("/api/v1/auth/**").permitAll()
						.anyRequest().authenticated());
		return http.build();
	}

	/**
	 * An expired access token often travels with the very request that needs a new one, so the public auth endpoints ignore the
	 * Authorization header instead of failing with 401. Logout is the exception: it needs the signed-in user.
	 */
	static BearerTokenResolver bearerTokenResolver() {
		DefaultBearerTokenResolver defaultResolver = new DefaultBearerTokenResolver();
		return request -> {
			String path = request.getRequestURI();
			if (path.startsWith(AUTH_PATH) && !path.equals(LOGOUT_PATH)) {
				return null;
			}
			return defaultResolver.resolve(request);
		};
	}

	/**
	 * The API authenticates with a bearer token, not a cookie, so credentials are not allowed and only the listed origins may call it.
	 */
	@Bean
	CorsConfigurationSource corsConfigurationSource(CorsProperty corsProperty) {
		CorsConfiguration configuration = new CorsConfiguration();
		configuration.setAllowedOrigins(corsProperty.allowedOrigin());
		configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
		configuration.setAllowedHeaders(List.of(HttpHeaders.AUTHORIZATION, HttpHeaders.CONTENT_TYPE, IdempotencyConstant.HEADER, TraceConstant.HEADER));
		configuration.setExposedHeaders(List.of(TraceConstant.HEADER, RateLimitFilter.LIMIT_HEADER, RateLimitFilter.REMAINING_HEADER,
				HttpHeaders.RETRY_AFTER, IdempotencyConstant.REPLAY_HEADER));
		configuration.setAllowCredentials(false);
		configuration.setMaxAge(CORS_MAX_AGE_SECOND);
		UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
		source.registerCorsConfiguration("/api/**", configuration);
		return source;
	}

	/**
	 * Stored hashes carry an id prefix such as {bcrypt}, so the algorithm can move to argon2 later without invalidating existing passwords.
	 */
	@Bean
	PasswordEncoder passwordEncoder() {
		return PasswordEncoderFactories.createDelegatingPasswordEncoder();
	}
}
