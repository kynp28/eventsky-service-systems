package com.eventsky.app.common.ratelimit;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RateLimitPropertyTest {

	@Test
	void mapEachCategoryToItsOwnLimit() {
		RateLimitProperty property = new RateLimitProperty(true, 60, 10, 300);

		assertThat(property.limitOf(RateLimitCategory.PUBLIC_SEARCH)).isEqualTo(60);
		assertThat(property.limitOf(RateLimitCategory.AUTH)).isEqualTo(10);
		assertThat(property.limitOf(RateLimitCategory.DEFAULT)).isEqualTo(300);
	}

	@Test
	void rejectALimitBelowOneSoTheApplicationFailsToStart() {
		assertThatThrownBy(() -> new RateLimitProperty(true, 0, 10, 300))
				.isInstanceOf(IllegalArgumentException.class).hasMessageContaining("at least 1");
		assertThatThrownBy(() -> new RateLimitProperty(true, 60, -1, 300)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> new RateLimitProperty(true, 60, 10, 0)).isInstanceOf(IllegalArgumentException.class);
	}
}
