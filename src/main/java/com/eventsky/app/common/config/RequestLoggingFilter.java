package com.eventsky.app.common.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingRequestWrapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.regex.Pattern;

/**
 * Dev-only: logs every incoming request (method, URI, query, headers, body) like a console.log in controllers.
 * Sensitive values (password, token, authorization, ...) are masked.
 */
@Component
@Profile("dev")
public class RequestLoggingFilter extends OncePerRequestFilter {

	private static final Logger log = LoggerFactory.getLogger("REQUEST");
	private static final int MAX_BODY = 5000;
	private static final Pattern SENSITIVE_JSON = Pattern.compile(
			"(\"(?:password|newPassword|currentPassword|token|refreshToken|accessToken|accountNumber)\"\\s*:\\s*)\"[^\"]*\"",
			Pattern.CASE_INSENSITIVE);

	@Override
	protected boolean shouldNotFilter(HttpServletRequest request) {
		String uri = request.getRequestURI();
		return uri.startsWith("/actuator") || uri.startsWith("/swagger-ui") || uri.startsWith("/v3/api-docs");
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		ContentCachingRequestWrapper wrapped = new ContentCachingRequestWrapper(request, MAX_BODY);
		try {
			chain.doFilter(wrapped, response);
		} finally {
			StringBuilder headers = new StringBuilder();
			for (String name : Collections.list(request.getHeaderNames())) {
				String value = isSensitiveHeader(name) ? "***" : request.getHeader(name);
				headers.append(name).append('=').append(value).append("; ");
			}
			String body = new String(wrapped.getContentAsByteArray(), StandardCharsets.UTF_8);
			body = SENSITIVE_JSON.matcher(body).replaceAll("$1\"***\"");
			log.info("--> {} {}{} | status={} | ip={}\n    headers: {}\n    body: {}",
					request.getMethod(),
					request.getRequestURI(),
					request.getQueryString() != null ? "?" + request.getQueryString() : "",
					response.getStatus(),
					request.getRemoteAddr(),
					headers,
					body.isBlank() ? "-" : body);
		}
	}

	private static boolean isSensitiveHeader(String name) {
		String n = name.toLowerCase();
		return n.equals("authorization") || n.equals("cookie") || n.equals("x-api-key");
	}
}
