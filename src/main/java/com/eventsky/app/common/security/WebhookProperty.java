package com.eventsky.app.common.security;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.security.web.util.matcher.IpAddressMatcher;

import java.util.List;

@ConfigurationProperties(prefix = "eventsky.webhook")
public record WebhookProperty(@DefaultValue("") String secret, @DefaultValue List<String> allowedIp) {

	public WebhookProperty {
		secret = secret == null ? "" : secret;
		allowedIp = allowedIp == null ? List.of() : allowedIp.stream().map(String::trim).filter(range -> !range.isEmpty()).toList();
		allowedIp.forEach(IpAddressMatcher::new);
	}

	/**
	 * A record prints every component, so without this the secret would reach any log line that prints the property.
	 */
	@Override
	public String toString() {
		return "WebhookProperty[secret=***, allowedIp=" + allowedIp + "]";
	}

	/**
	 * An empty list means no IP restriction, because the payment gateway is not chosen yet.
	 * Each entry is an address or a CIDR range, and a malformed entry fails at startup.
	 */
	public boolean isIpAllowed(String remoteAddress) {
		return allowedIp.isEmpty() || allowedIp.stream().anyMatch(range -> new IpAddressMatcher(range).matches(remoteAddress));
	}
}
