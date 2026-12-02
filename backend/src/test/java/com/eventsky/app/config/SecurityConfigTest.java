package com.eventsky.app.config;

import com.eventsky.app.common.security.CorsProperty;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class SecurityConfigTest {

	private final SecurityConfig config = new SecurityConfig();

	private CorsConfiguration corsFor(List<String> origin) {
		UrlBasedCorsConfigurationSource source = (UrlBasedCorsConfigurationSource) config.corsConfigurationSource(new CorsProperty(origin));
		return source.getCorsConfigurations().get("/api/**");
	}

	@Test
	void storePasswordsWithTheBcryptPrefixAndVerifyThem() {
		PasswordEncoder encoder = config.passwordEncoder();

		String hash = encoder.encode("Passw0rd!");

		assertThat(hash).startsWith("{bcrypt}");
		assertThat(encoder.matches("Passw0rd!", hash)).isTrue();
		assertThat(encoder.matches("passw0rd!", hash)).isFalse();
		assertThat(encoder.encode("Passw0rd!")).isNotEqualTo(hash);
	}

	@Test
	void acceptAnExistingBcryptHashOnceItCarriesThePrefix() {
		String legacy = "{bcrypt}" + new BCryptPasswordEncoder().encode("secret");

		assertThat(config.passwordEncoder().matches("secret", legacy)).isTrue();
	}

	@Test
	void allowOnlyTheListedOriginsOnTheApiPathAndNeverCredentials() {
		CorsConfiguration cors = corsFor(List.of("https://app.example.com"));

		assertThat(cors.getAllowedOrigins()).containsExactly("https://app.example.com");
		assertThat(cors.getAllowedMethods()).containsExactly("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS");
		assertThat(cors.getAllowCredentials()).isFalse();
		assertThat(cors.getMaxAge()).isEqualTo(3600L);
	}

	@Test
	void letTheBrowserSendAndReadTheHeadersTheApiUses() {
		CorsConfiguration cors = corsFor(List.of("https://app.example.com"));

		assertThat(cors.getAllowedHeaders()).containsExactlyInAnyOrder("Authorization", "Content-Type", "Idempotency-Key", "X-Trace-Id");
		assertThat(cors.getExposedHeaders()).containsExactlyInAnyOrder("X-Trace-Id", "X-RateLimit-Limit", "X-RateLimit-Remaining",
				"Retry-After", "Idempotent-Replayed");
	}

	private static String bearerFor(String path) {
		MockHttpServletRequest request = new MockHttpServletRequest("POST", path);
		request.setRequestURI(path);
		request.addHeader("Authorization", "Bearer some.expired.token");
		return SecurityConfig.bearerTokenResolver().resolve(request);
	}

	@Test
	void ignoreAStaleBearerTokenOnTheOpenAuthEndpoints() {
		for (String path : List.of("/api/v1/auth/login", "/api/v1/auth/refresh", "/api/v1/auth/register", "/api/v1/auth/verify-email",
				"/api/v1/auth/resend-verification")) {
			assertThat(bearerFor(path)).as(path).isNull();
		}
	}

	@Test
	void stillReadTheBearerTokenForLogoutAndEveryOtherEndpoint() {
		for (String path : List.of("/api/v1/auth/logout", "/api/v1/orders", "/api/v1/me")) {
			assertThat(bearerFor(path)).as(path).isEqualTo("some.expired.token");
		}
	}

	@Test
	void allowNoOriginWhenNothingIsConfiguredAndCoverOnlyTheApiPath() {
		UrlBasedCorsConfigurationSource source = (UrlBasedCorsConfigurationSource) config.corsConfigurationSource(new CorsProperty(List.of()));

		assertThat(source.getCorsConfigurations().keySet()).containsExactly("/api/**");
		assertThat(source.getCorsConfigurations().get("/api/**").getAllowedOrigins()).isEmpty();
	}
}
