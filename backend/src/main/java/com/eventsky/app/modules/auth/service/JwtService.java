package com.eventsky.app.modules.auth.service;

import com.eventsky.app.modules.auth.config.JwtProperty;
import com.eventsky.app.modules.user.entity.User;
import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import java.time.Instant;

/**
 * Creates the short-lived access token. The subject is the user id and the role claim carries the system role.
 */
@Service
@RequiredArgsConstructor
public class JwtService {

	static final String ISSUER = "eventsky";
	static final String ROLE_CLAIM = "role";

	private final JwtEncoder jwtEncoder;
	private final JwtProperty jwtProperty;

	public String createAccessToken(User user, Instant now) {
		JwtClaimsSet claims = JwtClaimsSet.builder()
				.issuer(ISSUER)
				.subject(user.getId().toString())
				.issuedAt(now)
				.expiresAt(now.plus(jwtProperty.accessTokenTtl()))
				.claim(ROLE_CLAIM, user.getSystemRole().name())
				.build();
		return jwtEncoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
	}

	/** Seconds the access token stays valid, sent to the client as expiresIn. */
	public long accessTokenTtlSecond() {
		return jwtProperty.accessTokenTtl().getSeconds();
	}
}
