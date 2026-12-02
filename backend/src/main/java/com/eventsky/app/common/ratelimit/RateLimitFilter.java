package com.eventsky.app.common.ratelimit;

import com.eventsky.app.common.exception.BusinessException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;
import org.springframework.web.servlet.ModelAndView;

import java.io.IOException;

import static com.eventsky.app.common.constants.ErrorCodeConstant.RATE_LIMITED;

/**
 * Not a Spring bean on purpose: a filter bean is also registered in the servlet container, where it would run before
 * Spring Security and could not see the logged-in user. SecurityConfig adds it to the security chain instead.
 * The 429 is rendered by GlobalExceptionHandler through the HandlerExceptionResolver, so it has the same shape as every other error.
 */
public class RateLimitFilter extends OncePerRequestFilter {

	private static final Logger log = LoggerFactory.getLogger(RateLimitFilter.class);

	public static final String LIMIT_HEADER = "X-RateLimit-Limit";
	public static final String REMAINING_HEADER = "X-RateLimit-Remaining";

	private final RateLimiter rateLimiter;
	private final RateLimitProperty property;
	private final HandlerExceptionResolver exceptionResolver;

	public RateLimitFilter(RateLimiter rateLimiter, RateLimitProperty property, HandlerExceptionResolver exceptionResolver) {
		this.rateLimiter = rateLimiter;
		this.property = property;
		this.exceptionResolver = exceptionResolver;
	}

	@Override
	protected boolean shouldNotFilter(HttpServletRequest request) {
		String path = request.getRequestURI();
		return !property.enabled()
				|| path.equals("/swagger-ui.html")
				|| isUnder(path, "/actuator")
				|| isUnder(path, "/swagger-ui")
				|| isUnder(path, "/v3/api-docs");
	}

	/**
	 * A plain startsWith would also exclude a path such as /actuator-admin, which is an ordinary endpoint that must be limited.
	 */
	private static boolean isUnder(String path, String prefix) {
		return path.equals(prefix) || path.startsWith(prefix + "/");
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		RateLimitCategory category = categoryOf(request);
		String key = category + ":" + identityOf(request, category);
		RateLimitResult result = rateLimiter.tryAcquire(key, property.limitOf(category));
		response.setHeader(LIMIT_HEADER, String.valueOf(result.limit()));
		response.setHeader(REMAINING_HEADER, String.valueOf(result.remaining()));
		if (result.allowed()) {
			chain.doFilter(request, response);
			return;
		}
		response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(result.retryAfterSecond()));
		if (result.firstRejection()) {
			log.warn("Rate limit exceeded key={} limit={}/min", key, result.limit());
		}
		ModelAndView rendered = exceptionResolver.resolveException(request, response, null, new BusinessException(HttpStatus.TOO_MANY_REQUESTS,
				"Too many requests, retry after " + result.retryAfterSecond() + " seconds", RATE_LIMITED));
		if (rendered == null) {
			response.sendError(HttpStatus.TOO_MANY_REQUESTS.value());
		}
	}

	private static RateLimitCategory categoryOf(HttpServletRequest request) {
		String path = request.getRequestURI();
		if (path.startsWith("/api/v1/auth/")) {
			return RateLimitCategory.AUTH;
		}
		boolean publicSearch = path.equals("/api/v1/categories") || path.equals("/api/v1/events") || path.startsWith("/api/v1/events/");
		return publicSearch && HttpMethod.GET.matches(request.getMethod()) ? RateLimitCategory.PUBLIC_SEARCH : RateLimitCategory.DEFAULT;
	}

	/**
	 * The address comes from the socket, not from X-Forwarded-For, which any client can set to dodge the limit.
	 */
	private static String identityOf(HttpServletRequest request, RateLimitCategory category) {
		Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
		boolean loggedIn = authentication != null && authentication.isAuthenticated() && !(authentication instanceof AnonymousAuthenticationToken);
		return category == RateLimitCategory.DEFAULT && loggedIn ? "user:" + authentication.getName() : "ip:" + request.getRemoteAddr();
	}
}
