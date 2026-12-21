package dev.perecollet.agentoffice.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;

import org.junit.jupiter.api.Test;

class IdleLimitTest {

	@Test
	void accepts_a_positive_duration() {
		assertThat(new IdleLimit(Duration.ofMillis(1)).value()).isEqualTo(Duration.ofMillis(1));
	}

	@Test
	void rejects_null() {
		assertThatThrownBy(() -> new IdleLimit(null)).isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void rejects_zero() {
		assertThatThrownBy(() -> new IdleLimit(Duration.ZERO)).isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void rejects_a_negative_duration() {
		assertThatThrownBy(() -> new IdleLimit(Duration.ofSeconds(-1))).isInstanceOf(IllegalArgumentException.class);
	}

}
