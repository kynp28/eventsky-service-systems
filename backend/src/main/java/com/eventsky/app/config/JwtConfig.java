package com.eventsky.app.config;

import com.eventsky.app.modules.auth.config.JwtProperty;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;

/**
 * Signs and checks the access token with one shared secret (HS256). The role claim becomes a ROLE_ authority, so
 * hasRole('ADMIN') works in @PreAuthorize.
 */
@Configuration
public class JwtConfig {

	private static SecretKey key(JwtProperty jwtProperty) {
		return new SecretKeySpec(jwtProperty.secret().getBytes(StandardCharsets.UTF_8), "HmacSHA256");
	}

	@Bean
	public JwtEncoder jwtEncoder(JwtProperty jwtProperty) {
		return new NimbusJwtEncoder(new ImmutableSecret<>(key(jwtProperty)));
	}

	@Bean
	public JwtDecoder jwtDecoder(JwtProperty jwtProperty) {
		return NimbusJwtDecoder.withSecretKey(key(jwtProperty)).macAlgorithm(MacAlgorithm.HS256).build();
	}

	@Bean
	public JwtAuthenticationConverter jwtAuthenticationConverter() {
		JwtGrantedAuthoritiesConverter authorities = new JwtGrantedAuthoritiesConverter();
		authorities.setAuthoritiesClaimName("role");
		authorities.setAuthorityPrefix("ROLE_");
		JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
		converter.setJwtGrantedAuthoritiesConverter(authorities);
		return converter;
	}
}
