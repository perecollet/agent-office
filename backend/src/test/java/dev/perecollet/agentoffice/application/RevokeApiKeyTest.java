package dev.perecollet.agentoffice.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import dev.perecollet.agentoffice.domain.model.ApiKey;
import dev.perecollet.agentoffice.domain.model.ApiKeyId;
import dev.perecollet.agentoffice.domain.model.OwnerId;
import dev.perecollet.agentoffice.domain.port.ApiKeyRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RevokeApiKeyTest {

	private static final OwnerId OWNER = new OwnerId(UUID.randomUUID());
	private static final ApiKeyId ID = new ApiKeyId(UUID.randomUUID());
	private static final Instant NOW = Instant.parse("2026-12-21T08:00:00Z");

	@Mock
	private ApiKeyRepository keys;

	private RevokeApiKey revokeApiKey;

	@BeforeEach
	void create_the_use_case_with_a_fixed_clock() {
		revokeApiKey = new RevokeApiKey(keys, Clock.fixed(NOW, ZoneOffset.UTC));
	}

	@Test
	void revokes_an_active_key_now() {
		when(keys.find(OWNER, ID)).thenReturn(Optional.of(key(null)));

		revokeApiKey.execute(OWNER, ID);

		verify(keys).revoke(ID, NOW);
	}

	@Test
	void revoking_a_revoked_key_changes_nothing_and_does_not_fail() {
		when(keys.find(OWNER, ID)).thenReturn(Optional.of(key(NOW.minusSeconds(60))));

		assertThatCode(() -> revokeApiKey.execute(OWNER, ID)).doesNotThrowAnyException();

		verify(keys, never()).revoke(any(ApiKeyId.class), any(Instant.class));
	}

	@Test
	void a_key_that_does_not_exist_or_belongs_to_another_owner_is_not_found() {
		when(keys.find(OWNER, ID)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> revokeApiKey.execute(OWNER, ID)).isInstanceOf(ApiKeyNotFoundException.class);

		verify(keys, never()).revoke(any(ApiKeyId.class), any(Instant.class));
	}

	private static ApiKey key(Instant revokedAt) {
		return new ApiKey(ID, OWNER, "ao_12345678", "hash", NOW.minusSeconds(3600), revokedAt);
	}

}
