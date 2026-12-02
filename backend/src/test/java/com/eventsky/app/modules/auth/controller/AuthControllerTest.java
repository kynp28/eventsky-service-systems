package com.eventsky.app.modules.auth.controller;

import com.eventsky.app.common.exception.BusinessException;
import com.eventsky.app.common.exception.GlobalExceptionHandler;
import com.eventsky.app.modules.auth.dto.RegisterRequest;
import com.eventsky.app.modules.auth.dto.RegisterResponse;
import com.eventsky.app.modules.auth.dto.ResendVerificationRequest;
import com.eventsky.app.modules.auth.dto.VerifyEmailRequest;
import com.eventsky.app.modules.auth.dto.VerifyEmailResponse;
import com.eventsky.app.modules.auth.service.AuthService;
import com.eventsky.app.modules.user.constants.UserStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.assertj.core.api.Assertions.assertThat;

/** The auth endpoints at the controller layer; who may call them is checked in AuthControllerSecurityTest. */
class AuthControllerTest {

	private static final String VALID_REGISTER = """
			{"email":"somchai@example.com","password":"Passw0rd!","fullName":"Somchai Jaidee","phone":"0812345678",
			 "pdpaConsent":true,"marketingOptIn":false}""";

	private final UUID userId = UUID.randomUUID();
	private AuthService service;
	private MockMvc mvc;

	@BeforeEach
	void setUp() {
		service = mock(AuthService.class);
		mvc = MockMvcBuilders.standaloneSetup(new AuthController(service)).setControllerAdvice(new GlobalExceptionHandler()).build();
	}

	private static String registerWith(String field, String value) {
		return VALID_REGISTER.replaceFirst("\"" + field + "\":(\"[^\"]*\"|true|false)", "\"" + field + "\":" + value);
	}

	private void assertRegisterRejected(String body, String messagePart) throws Exception {
		mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.success").value(false))
				.andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
				.andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString(messagePart)));
		verify(service, never()).register(any());
	}

	// register

	@Test
	void registerAnswers201WithTheNewUserIdAndPendingStatus() throws Exception {
		when(service.register(any())).thenReturn(new RegisterResponse(userId, UserStatus.PENDING_VERIFICATION));

		mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(VALID_REGISTER))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.success").value(true))
				.andExpect(jsonPath("$.data.userId").value(userId.toString()))
				.andExpect(jsonPath("$.data.status").value("PENDING_VERIFICATION"));
	}

	@Test
	void registerPassesTheBodyFieldsToTheService() throws Exception {
		when(service.register(any())).thenReturn(new RegisterResponse(userId, UserStatus.PENDING_VERIFICATION));

		mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(VALID_REGISTER));

		ArgumentCaptor<RegisterRequest> captor = ArgumentCaptor.forClass(RegisterRequest.class);
		verify(service).register(captor.capture());
		assertThat(captor.getValue().email()).isEqualTo("somchai@example.com");
		assertThat(captor.getValue().fullName()).isEqualTo("Somchai Jaidee");
		assertThat(captor.getValue().pdpaConsent()).isTrue();
		assertThat(captor.getValue().marketingOptIn()).isFalse();
	}

	@Test
	void registerAcceptsABodyWithoutThePhoneAndTheMarketingChoice() throws Exception {
		when(service.register(any())).thenReturn(new RegisterResponse(userId, UserStatus.PENDING_VERIFICATION));

		mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content("""
				{"email":"somchai@example.com","password":"Passw0rd!","fullName":"Somchai","pdpaConsent":true}"""))
				.andExpect(status().isCreated());
	}

	@Test
	void registerRequiresThePdpaConsentToBeTrue() throws Exception {
		assertRegisterRejected(registerWith("pdpaConsent", "false"), "pdpaConsent: must be accepted");
	}

	@Test
	void registerTreatsAMissingConsentAsRefused() throws Exception {
		assertRegisterRejected("""
				{"email":"somchai@example.com","password":"Passw0rd!","fullName":"Somchai"}""", "pdpaConsent");
	}

	@Test
	void registerRejectsAnInvalidOrMissingEmail() throws Exception {
		assertRegisterRejected(registerWith("email", "\"not-an-email\""), "email");
		assertRegisterRejected(registerWith("email", "\"\""), "email");
	}

	@Test
	void registerRejectsAWeakPassword() throws Exception {
		assertRegisterRejected(registerWith("password", "\"short1\""), "password");
		assertRegisterRejected(registerWith("password", "\"onlyletters\""), "password: must contain a letter and a digit");
		assertRegisterRejected(registerWith("password", "\"12345678\""), "password: must contain a letter and a digit");
		assertRegisterRejected(registerWith("password", "\"" + "a1".repeat(40) + "\""), "password");
	}

	@Test
	void registerDoesNotEchoThePasswordInTheError() throws Exception {
		mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(registerWith("password", "\"onlyletters\"")))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("onlyletters"))));
	}

	@Test
	void registerRejectsABlankNameAndABadPhone() throws Exception {
		assertRegisterRejected(registerWith("fullName", "\"  \""), "fullName");
		assertRegisterRejected(registerWith("phone", "\"abc\""), "phone");
	}

	@Test
	void registerRejectsAMalformedBody() throws Exception {
		mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content("{not json"))
				.andExpect(status().isBadRequest());
		verify(service, never()).register(any());
	}

	@Test
	void registerKeepsTheConflictFromTheService() throws Exception {
		when(service.register(any())).thenThrow(new BusinessException(HttpStatus.CONFLICT, "This email is already registered", "EMAIL_ALREADY_EXISTS"));

		mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(VALID_REGISTER))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.success").value(false))
				.andExpect(jsonPath("$.code").value("EMAIL_ALREADY_EXISTS"));
	}

	// verify email

	@Test
	void verifyAnswers200WithTheActiveStatus() throws Exception {
		when(service.verifyEmail(any())).thenReturn(new VerifyEmailResponse(userId, UserStatus.ACTIVE));

		mvc.perform(post("/api/v1/auth/verify-email").contentType(MediaType.APPLICATION_JSON).content("{\"token\":\"abc\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.success").value(true))
				.andExpect(jsonPath("$.data.userId").value(userId.toString()))
				.andExpect(jsonPath("$.data.status").value("ACTIVE"));
		ArgumentCaptor<VerifyEmailRequest> captor = ArgumentCaptor.forClass(VerifyEmailRequest.class);
		verify(service).verifyEmail(captor.capture());
		assertThat(captor.getValue().token()).isEqualTo("abc");
	}

	@Test
	void verifyRejectsAMissingOrBlankToken() throws Exception {
		for (String body : new String[] {"{}", "{\"token\":\"\"}", "{\"token\":\"   \"}"}) {
			mvc.perform(post("/api/v1/auth/verify-email").contentType(MediaType.APPLICATION_JSON).content(body))
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
		}
		verify(service, never()).verifyEmail(any());
	}

	@Test
	void verifyKeepsTheInvalidTokenErrorFromTheService() throws Exception {
		when(service.verifyEmail(any())).thenThrow(new BusinessException(HttpStatus.BAD_REQUEST, "invalid", "TOKEN_INVALID_OR_EXPIRED"));

		mvc.perform(post("/api/v1/auth/verify-email").contentType(MediaType.APPLICATION_JSON).content("{\"token\":\"abc\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("TOKEN_INVALID_OR_EXPIRED"));
	}

	// resend

	@Test
	void resendAnswers200WithoutData() throws Exception {
		mvc.perform(post("/api/v1/auth/resend-verification").contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"somchai@example.com\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.success").value(true))
				.andExpect(jsonPath("$.data").doesNotExist());
		ArgumentCaptor<ResendVerificationRequest> captor = ArgumentCaptor.forClass(ResendVerificationRequest.class);
		verify(service).resendVerification(captor.capture());
		assertThat(captor.getValue().email()).isEqualTo("somchai@example.com");
	}

	@Test
	void resendRejectsAMissingOrInvalidEmail() throws Exception {
		for (String body : new String[] {"{}", "{\"email\":\"\"}", "{\"email\":\"nope\"}"}) {
			mvc.perform(post("/api/v1/auth/resend-verification").contentType(MediaType.APPLICATION_JSON).content(body))
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
		}
		verify(service, never()).resendVerification(any());
	}

	@Test
	void resendAnswers429WithRetryAfterWhenTheLimitIsReached() throws Exception {
		doThrow(BusinessException.tooManyRequests("slow down", 600)).when(service).resendVerification(any());

		mvc.perform(post("/api/v1/auth/resend-verification").contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"somchai@example.com\"}"))
				.andExpect(status().isTooManyRequests())
				.andExpect(header().string("Retry-After", "600"))
				.andExpect(jsonPath("$.code").value("RATE_LIMITED"));
	}
}
