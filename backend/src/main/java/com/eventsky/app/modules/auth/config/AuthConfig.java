package com.eventsky.app.modules.auth.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties({AuthProperty.class, JwtProperty.class})
public class AuthConfig {
}
