package com.eventsky.app.common.idempotency;

import com.eventsky.app.common.constants.IdempotencyConstant;
import com.eventsky.app.common.exception.BaseException;
import com.eventsky.app.common.response.ApiErrorDetail;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.util.ContentCachingResponseWrapper;
import org.springframework.web.util.WebUtils;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

import static com.eventsky.app.common.constants.ErrorCodeConstant.VALIDATION_ERROR;

@Component
public class IdempotencyInterceptor implements HandlerInterceptor {

	private static final Pattern UUID_PATTERN = Pattern.compile("[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}");
	private static final String REF_ATTRIBUTE = IdempotencyInterceptor.class.getName() + ".ref";

	private final IdempotencyService service;

	public IdempotencyInterceptor(IdempotencyService service) {
		this.service = service;
	}

	@Override
	public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws IOException {
		if (!(handler instanceof HandlerMethod method) || !method.hasMethodAnnotation(Idempotent.class)) {
			return true;
		}
		String key = readKey(request);
		CachedBodyRequest cachedRequest = WebUtils.getNativeRequest(request, CachedBodyRequest.class);
		if (cachedRequest == null && !IdempotencyFilter.isJsonOrAbsent(request.getContentType())) {
			throw new BaseException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, HttpStatus.UNSUPPORTED_MEDIA_TYPE.name(),
					"An idempotent endpoint accepts a JSON body only");
		}
		if (cachedRequest == null || WebUtils.getNativeResponse(response, ContentCachingResponseWrapper.class) == null) {
			throw new IllegalStateException("IdempotencyFilter must run before an @Idempotent handler");
		}
		IdempotencyKeyRef ref = new IdempotencyKeyRef(scopeUser(), request.getMethod(), request.getRequestURI(), key);
		Optional<IdempotencyRecord> replay = service.begin(ref, sha256(cachedRequest.getBody()));
		if (replay.isPresent()) {
			writeReplay(response, replay.get());
			return false;
		}
		request.setAttribute(REF_ATTRIBUTE, ref);
		return true;
	}

	/**
	 * Only a successful response is stored. A failure releases the key so the client can retry with it.
	 */
	@Override
	public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
		IdempotencyKeyRef ref = (IdempotencyKeyRef) request.getAttribute(REF_ATTRIBUTE);
		if (ref == null) {
			return;
		}
		ContentCachingResponseWrapper wrappedResponse = WebUtils.getNativeResponse(response, ContentCachingResponseWrapper.class);
		if (ex == null && response.getStatus() / 100 == 2 && wrappedResponse != null) {
			service.complete(ref, response.getStatus(), response.getContentType(),
					new String(wrappedResponse.getContentAsByteArray(), StandardCharsets.UTF_8));
		} else {
			service.release(ref);
		}
	}

	private static String readKey(HttpServletRequest request) {
		String key = request.getHeader(IdempotencyConstant.HEADER);
		if (key == null || key.isBlank()) {
			throw invalidKey("is required");
		}
		if (!UUID_PATTERN.matcher(key).matches()) {
			throw invalidKey("must be a UUID");
		}
		return key.toLowerCase(Locale.ROOT);
	}

	private static BaseException invalidKey(String issue) {
		return new BaseException(HttpStatus.BAD_REQUEST, VALIDATION_ERROR, "Validation failed",
				List.of(new ApiErrorDetail(IdempotencyConstant.HEADER, issue)));
	}

	private static String scopeUser() {
		Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
		return authentication == null || authentication instanceof AnonymousAuthenticationToken ? "" : authentication.getName();
	}

	private static void writeReplay(HttpServletResponse response, IdempotencyRecord record) throws IOException {
		response.setStatus(record.getResponseStatus());
		response.setHeader(IdempotencyConstant.REPLAY_HEADER, "true");
		if (record.getResponseContentType() != null) {
			response.setContentType(record.getResponseContentType());
		}
		if (record.getResponseBody() != null) {
			response.getOutputStream().write(record.getResponseBody().getBytes(StandardCharsets.UTF_8));
		}
	}

	private static String sha256(byte[] body) {
		try {
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(body));
		} catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException("SHA-256 is required by the JDK", ex);
		}
	}
}
