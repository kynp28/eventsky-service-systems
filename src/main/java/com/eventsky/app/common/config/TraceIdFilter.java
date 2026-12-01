package com.eventsky.app.common.config;

import com.eventsky.app.common.constants.TraceConstant;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Runs before the security chain so every response, including 401/403, can carry the same traceId.
 * A client-supplied id is reused only when it is a short token, to keep log lines from being forged.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class TraceIdFilter extends OncePerRequestFilter {

	private static final Pattern VALID_TRACE_ID = Pattern.compile("[A-Za-z0-9-]{1,64}");

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		String traceId = request.getHeader(TraceConstant.HEADER);
		if (traceId == null || !VALID_TRACE_ID.matcher(traceId).matches()) {
			traceId = UUID.randomUUID().toString();
		}
		MDC.put(TraceConstant.MDC_KEY, traceId);
		response.setHeader(TraceConstant.HEADER, traceId);
		try {
			chain.doFilter(request, response);
		} finally {
			MDC.remove(TraceConstant.MDC_KEY);
		}
	}
}
