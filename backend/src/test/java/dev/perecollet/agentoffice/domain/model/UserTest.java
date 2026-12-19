package dev.perecollet.agentoffice.domain.model;

import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class UserTest {

	@ParameterizedTest
	@NullSource
	@ValueSource(strings = { "", " \t" })
	void rejects_a_missing_or_blank_login(String login) {
		assertThatIllegalArgumentException().isThrownBy(() -> new User(OwnerId.SINGLE, 1, login));
	}

	@Test
	void rejects_a_missing_id() {
		assertThatIllegalArgumentException().isThrownBy(() -> new User(null, 1, "alice"));
	}

}
