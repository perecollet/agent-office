package dev.perecollet.agentoffice.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import dev.perecollet.agentoffice.domain.model.ApiKey;
import dev.perecollet.agentoffice.domain.model.ApiKeyId;
import dev.perecollet.agentoffice.domain.model.OwnerId;
import dev.perecollet.agentoffice.domain.port.ApiKeyRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ListApiKeysTest {

	private static final OwnerId OWNER = new OwnerId(UUID.randomUUID());
	private static final Instant NOW = Instant.parse("2026-12-21T08:00:00Z");

	@Mock
	private ApiKeyRepository keys;

	@Test
	void returns_the_keys_of_the_owner_in_the_order_of_the_repository() {
		ApiKey newest = key(NOW.plusSeconds(60), null);
		ApiKey oldest = key(NOW, NOW.plusSeconds(10));
		when(keys.findAll(OWNER)).thenReturn(List.of(newest, oldest));

		assertThat(new ListApiKeys(keys).execute(OWNER)).containsExactly(newest, oldest);
	}

	private static ApiKey key(Instant createdAt, Instant revokedAt) {
		return new ApiKey(new ApiKeyId(UUID.randomUUID()), OWNER, "ao_12345678", "hash", createdAt, revokedAt);
	}

}
