package com.eventsky.app.modules.auth.controller;

import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;

import java.lang.reflect.Method;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Login and refresh are public because the caller has no access token yet; logout needs one. This pins that choice, so a later change
 * has to change this test on purpose. The URL rule in SecurityConfig and the token check are proven only by running the app.
 */
class SessionControllerSecurityTest {

	private static Method method(String name) throws Exception {
		for (Method method : SessionController.class.getDeclaredMethods()) {
			if (method.getName().equals(name)) {
				return method;
			}
		}
		throw new NoSuchMethodException(name);
	}

	@Test
	void theControllerIsPublicByDefault() {
		PreAuthorize rule = SessionController.class.getAnnotation(PreAuthorize.class);

		assertThat(rule).isNotNull();
		assertThat(rule.value()).isEqualTo("permitAll()");
	}

	@Test
	void loginAndRefreshAddNoRuleOfTheirOwn() throws Exception {
		assertThat(method("login").isAnnotationPresent(PreAuthorize.class)).isFalse();
		assertThat(method("refresh").isAnnotationPresent(PreAuthorize.class)).isFalse();
	}

	@Test
	void logoutRequiresASignedInUser() throws Exception {
		PreAuthorize rule = method("logout").getAnnotation(PreAuthorize.class);

		assertThat(rule).isNotNull();
		assertThat(rule.value()).isEqualTo("isAuthenticated()");
	}
}
