package dev.perecollet.agentoffice.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class AppVersionTest {

	@Test
	void keeps_its_value() {
		assertThat(new AppVersion("1.2.3").value()).isEqualTo("1.2.3");
	}

	@ParameterizedTest
	@NullSource
	@ValueSource(strings = { "", " " })
	void rejects_a_missing_value(String value) {
		assertThatIllegalArgumentException().isThrownBy(() -> new AppVersion(value));
	}

}
