package com.eventsky.app.common.idempotency;

import com.eventsky.app.common.constants.IdempotencyConstant;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.InvalidMediaTypeException;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingResponseWrapper;

import java.io.IOException;
import java.util.Set;

/**
 * Buffers the request body and the response body of requests that carry an Idempotency-Key, so the interceptor
 * can hash the body before the handler runs and store the response after it. Requests without the header, reads
 * and non-JSON bodies (file uploads, forms) pass untouched, so they are neither buffered in memory nor capped at 1 MB.
 * Not a Spring bean on purpose: SecurityConfig adds it to the security chain after the authorization check, so a request
 * that was rate limited or rejected as unauthorized never has its body read.
 */
public class IdempotencyFilter extends OncePerRequestFilter {

	static final int MAX_BODY_BYTE = 1_048_576;

	private static final Set<String> BODY_METHOD = Set.of("POST", "PUT", "PATCH", "DELETE");

	@Override
	protected boolean shouldNotFilter(HttpServletRequest request) {
		return request.getHeader(IdempotencyConstant.HEADER) == null
				|| !BODY_METHOD.contains(request.getMethod())
				|| !isJsonOrAbsent(request.getContentType());
	}

	/**
	 * A missing content type is kept because an endpoint such as a refund may take no body at all.
	 */
	static boolean isJsonOrAbsent(String contentType) {
		if (contentType == null) {
			return true;
		}
		try {
			MediaType type = MediaType.parseMediaType(contentType);
			return MediaType.APPLICATION_JSON.isCompatibleWith(type) || type.getSubtype().endsWith("+json");
		} catch (InvalidMediaTypeException ex) {
			return false;
		}
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		byte[] body = request.getInputStream().readNBytes(MAX_BODY_BYTE + 1);
		if (body.length > MAX_BODY_BYTE) {
			response.sendError(HttpServletResponse.SC_REQUEST_ENTITY_TOO_LARGE);
			return;
		}
		ContentCachingResponseWrapper wrappedResponse = new ContentCachingResponseWrapper(response);
		try {
			chain.doFilter(new CachedBodyRequest(request, body), wrappedResponse);
		} finally {
			wrappedResponse.copyBodyToResponse();
		}
	}
}
