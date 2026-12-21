package dev.perecollet.agentoffice.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import dev.perecollet.agentoffice.domain.model.ApiKey;
import dev.perecollet.agentoffice.domain.model.ApiKeyId;
import dev.perecollet.agentoffice.domain.model.LoginAllowlist;
import dev.perecollet.agentoffice.domain.model.OwnerId;
import dev.perecollet.agentoffice.domain.model.User;
import dev.perecollet.agentoffice.domain.port.ApiKeyRepository;
import dev.perecollet.agentoffice.domain.port.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AuthenticateApiKeyTest {

	private static final String KEY = "ao_abcdefghijklmnopqrstuvwxyz0123456789ABCDEFG";
	private static final OwnerId OWNER = new OwnerId(UUID.randomUUID());
	private static final Instant NOW = Instant.parse("2026-12-21T08:00:00Z");

	private final String hash = ApiKey.hashOf(KEY);

	@Mock
	private ApiKeyRepository keys;

	@Mock
	private UserRepository users;

	private AuthenticateApiKey authenticate;

	@BeforeEach
	void create_the_use_case_with_an_allowlist() {
		authenticate = new AuthenticateApiKey(keys, users, new LoginAllowlist(List.of("Alice")));
	}

	@ParameterizedTest
	@NullSource
	@ValueSource(strings = { "", "  " })
	void an_empty_key_is_rejected_without_asking_anyone(String key) {
		assertThat(authenticate.execute(key)).isEmpty();

		verifyNoInteractions(keys, users);
	}

	@Test
	void an_unknown_key_is_rejected() {
		when(keys.findByHash(hash)).thenReturn(Optional.empty());

		assertThat(authenticate.execute(KEY)).isEmpty();
	}

	@Test
	void a_revoked_key_is_rejected() {
		when(keys.findByHash(hash)).thenReturn(Optional.of(key(NOW)));

		assertThat(authenticate.execute(KEY)).isEmpty();
	}

	@Test
	void a_key_of_a_user_that_does_not_exist_is_rejected() {
		when(keys.findByHash(hash)).thenReturn(Optional.of(key(null)));
		when(users.findById(OWNER)).thenReturn(Optional.empty());

		assertThat(authenticate.execute(KEY)).isEmpty();
	}

	@Test
	void a_key_of_a_user_that_is_not_on_the_allowlist_is_rejected() {
		when(keys.findByHash(hash)).thenReturn(Optional.of(key(null)));
		when(users.findById(OWNER)).thenReturn(Optional.of(new User(OWNER, 1L, "mallory")));

		assertThat(authenticate.execute(KEY)).isEmpty();
	}

	@Test
	void an_active_key_of_an_allowed_user_gives_its_owner_ignoring_the_case_of_the_login() {
		when(keys.findByHash(hash)).thenReturn(Optional.of(key(null)));
		when(users.findById(OWNER)).thenReturn(Optional.of(new User(OWNER, 1L, "aLICE")));

		assertThat(authenticate.execute(KEY)).contains(OWNER);
	}

	@Test
	void looks_the_key_up_by_its_hash_and_never_passes_it_in_clear() {
		when(keys.findByHash(hash)).thenReturn(Optional.of(key(null)));
		when(users.findById(OWNER)).thenReturn(Optional.of(new User(OWNER, 1L, "alice")));

		authenticate.execute(KEY);

		verify(keys).findByHash(hash);
		verify(users).findById(OWNER);
		verifyNoMoreInteractions(keys, users);
	}

	private ApiKey key(Instant revokedAt) {
		return new ApiKey(new ApiKeyId(UUID.randomUUID()), OWNER, KEY.substring(0, 11), hash, NOW.minusSeconds(3600),
				revokedAt);
	}

}
