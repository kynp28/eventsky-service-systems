package com.eventsky.app.modules.auth.controller;

import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;

import java.lang.reflect.Method;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * All three endpoints are public: nobody can be logged in before they have an account or a verified email. This pins that choice, so
 * a later change that makes one of them require a role has to change this test on purpose.
 */
class AuthControllerSecurityTest {

	@Test
	void theControllerDeclaresItselfPublicExplicitly() {
		PreAuthorize rule = AuthController.class.getAnnotation(PreAuthorize.class);

		assertThat(rule).isNotNull();
		assertThat(rule.value()).isEqualTo("permitAll()");
	}

	@Test
	void noEndpointNarrowsTheAccessWithItsOwnRule() {
		Method[] endpoint = Arrays.stream(AuthController.class.getDeclaredMethods())
				.filter(method -> method.isAnnotationPresent(PostMapping.class)).toArray(Method[]::new);

		assertThat(endpoint).hasSize(3);
		for (Method method : endpoint) {
			assertThat(method.isAnnotationPresent(PreAuthorize.class)).as(method.getName()).isFalse();
		}
	}
}
