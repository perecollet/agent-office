package dev.perecollet.agentoffice.domain.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

class LoginAllowlistTest {

	@Test
	void ignores_case_and_spaces_around_the_logins() {
		LoginAllowlist allowlist = new LoginAllowlist(List.of(" Alice ", "BOB"));

		assertThat(allowlist.allows("alice")).isTrue();
		assertThat(allowlist.allows("ALICE ")).isTrue();
		assertThat(allowlist.allows("bob")).isTrue();
		assertThat(allowlist.allows("carol")).isFalse();
		assertThat(allowlist.allows("ali ce")).isFalse();
	}

	@Test
	void lets_nobody_in_when_it_is_empty_or_has_only_blanks() {
		for (LoginAllowlist allowlist : List.of(new LoginAllowlist(List.of()), new LoginAllowlist(List.of("", " ")))) {
			assertThat(allowlist.allows("alice")).isFalse();
			assertThat(allowlist.allows("")).isFalse();
			assertThat(allowlist.allows(" ")).isFalse();
		}
	}

	@Test
	void rejects_a_missing_login() {
		assertThat(new LoginAllowlist(List.of("alice")).allows(null)).isFalse();
	}

	@Test
	void compares_without_the_rules_of_the_default_locale() {
		assertThat(new LoginAllowlist(List.of("I")).allows("i")).isTrue();
	}

}
