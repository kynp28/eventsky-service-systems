package com.eventsky.app.modules.auth.controller;

import com.eventsky.app.common.exception.BusinessException;
import com.eventsky.app.common.exception.GlobalExceptionHandler;
import com.eventsky.app.modules.auth.dto.LoginRequest;
import com.eventsky.app.modules.auth.dto.LogoutRequest;
import com.eventsky.app.modules.auth.dto.RefreshRequest;
import com.eventsky.app.modules.auth.dto.TokenResponse;
import com.eventsky.app.modules.auth.dto.UserSummary;
import com.eventsky.app.modules.auth.service.SessionService;
import com.eventsky.app.modules.user.constant.SystemRole;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Login, refresh and logout at the controller layer; who may call them is checked in SessionControllerSecurityTest. */
class SessionControllerTest {

	private final UUID userId = UUID.randomUUID();
	private SessionService service;
	private MockMvc mvc;

	@BeforeEach
	void setUp() {
		service = mock(SessionService.class);
		mvc = MockMvcBuilders.standaloneSetup(new SessionController(service))
				.setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver())
				.setControllerAdvice(new GlobalExceptionHandler())
				.build();
		Jwt jwt = Jwt.withTokenValue("t").header("alg", "HS256").subject(userId.toString()).build();
		SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
	}

	@AfterEach
	void tearDown() {
		SecurityContextHolder.clearContext();
	}

	private TokenResponse tokens() {
		return TokenResponse.of("access-token", "refresh-token", 900, new UserSummary(userId, "Somchai Jaidee", SystemRole.USER));
	}

	private void postJson(String path, String body, int expectedStatus) throws Exception {
		mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().is(expectedStatus));
	}

	// login

	@Test
	void loginAnswers200WithTheTokensAndTheUser() throws Exception {
		when(service.login(any())).thenReturn(tokens());

		mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
						.content("{\"email\":\"somchai@example.com\",\"password\":\"Passw0rd!\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.success").value(true))
				.andExpect(jsonPath("$.data.accessToken").value("access-token"))
				.andExpect(jsonPath("$.data.refreshToken").value("refresh-token"))
				.andExpect(jsonPath("$.data.tokenType").value("Bearer"))
				.andExpect(jsonPath("$.data.expiresIn").value(900))
				.andExpect(jsonPath("$.data.user.id").value(userId.toString()))
				.andExpect(jsonPath("$.data.user.fullName").value("Somchai Jaidee"))
				.andExpect(jsonPath("$.data.user.systemRole").value("USER"));
		ArgumentCaptor<LoginRequest> captor = ArgumentCaptor.forClass(LoginRequest.class);
		verify(service).login(captor.capture());
		assertThat(captor.getValue().email()).isEqualTo("somchai@example.com");
		assertThat(captor.getValue().password()).isEqualTo("Passw0rd!");
	}

	@Test
	void loginRejectsAMissingOrInvalidBody() throws Exception {
		for (String body : new String[] {"{}", "{\"email\":\"\",\"password\":\"x\"}", "{\"email\":\"nope\",\"password\":\"x\"}",
				"{\"email\":\"somchai@example.com\"}", "{\"email\":\"somchai@example.com\",\"password\":\"\"}"}) {
			postJson("/api/v1/auth/login", body, 400);
		}
		verify(service, never()).login(any());
	}

	@Test
	void loginKeepsTheStatusAndCodeOfEachFailure() throws Exception {
		Object[][] failure = {{HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS"}, {HttpStatus.FORBIDDEN, "ACCOUNT_LOCKED"},
				{HttpStatus.FORBIDDEN, "EMAIL_NOT_VERIFIED"}, {HttpStatus.FORBIDDEN, "ACCOUNT_SUSPENDED"}};
		for (Object[] each : failure) {
			org.mockito.Mockito.doThrow(new BusinessException((HttpStatus) each[0], "failed", (String) each[1])).when(service).login(any());

			mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
							.content("{\"email\":\"somchai@example.com\",\"password\":\"Passw0rd!\"}"))
					.andExpect(status().is(((HttpStatus) each[0]).value()))
					.andExpect(jsonPath("$.success").value(false))
					.andExpect(jsonPath("$.code").value((String) each[1]));
		}
	}

	// refresh

	@Test
	void refreshAnswers200WithANewPair() throws Exception {
		when(service.refresh(any())).thenReturn(tokens());

		mvc.perform(post("/api/v1/auth/refresh").contentType(MediaType.APPLICATION_JSON).content("{\"refreshToken\":\"old\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.data.accessToken").value("access-token"));
		ArgumentCaptor<RefreshRequest> captor = ArgumentCaptor.forClass(RefreshRequest.class);
		verify(service).refresh(captor.capture());
		assertThat(captor.getValue().refreshToken()).isEqualTo("old");
	}

	@Test
	void refreshRejectsAMissingOrBlankToken() throws Exception {
		for (String body : new String[] {"{}", "{\"refreshToken\":\"\"}", "{\"refreshToken\":\"  \"}"}) {
			postJson("/api/v1/auth/refresh", body, 400);
		}
		verify(service, never()).refresh(any());
	}

	@Test
	void refreshAnswers401WithTheReuseCode() throws Exception {
		when(service.refresh(any())).thenThrow(new BusinessException(HttpStatus.UNAUTHORIZED, "reused", "REFRESH_TOKEN_REUSED"));

		mvc.perform(post("/api/v1/auth/refresh").contentType(MediaType.APPLICATION_JSON).content("{\"refreshToken\":\"used\"}"))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value("REFRESH_TOKEN_REUSED"));
	}

	// logout

	@Test
	void logoutAnswers200AndUsesTheUserFromTheAccessToken() throws Exception {
		mvc.perform(post("/api/v1/auth/logout").contentType(MediaType.APPLICATION_JSON).content("{\"refreshToken\":\"mine\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.success").value(true))
				.andExpect(jsonPath("$.data").doesNotExist());
		ArgumentCaptor<LogoutRequest> captor = ArgumentCaptor.forClass(LogoutRequest.class);
		verify(service).logout(org.mockito.ArgumentMatchers.eq(userId), captor.capture());
		assertThat(captor.getValue().refreshToken()).isEqualTo("mine");
	}

	@Test
	void logoutRejectsAMissingToken() throws Exception {
		postJson("/api/v1/auth/logout", "{}", 400);

		verify(service, never()).logout(any(), any());
	}
}
