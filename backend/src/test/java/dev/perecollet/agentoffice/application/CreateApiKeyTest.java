package dev.perecollet.agentoffice.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import dev.perecollet.agentoffice.domain.model.ApiKey;
import dev.perecollet.agentoffice.domain.model.ApiKeyId;
import dev.perecollet.agentoffice.domain.model.NewApiKey;
import dev.perecollet.agentoffice.domain.model.OwnerId;
import dev.perecollet.agentoffice.domain.port.ApiKeyRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CreateApiKeyTest {

	private static final OwnerId OWNER = new OwnerId(UUID.randomUUID());
	private static final Instant NOW = Instant.parse("2026-12-21T08:00:00Z");

	@Mock
	private ApiKeyRepository keys;

	private CreateApiKey createApiKey;

	@BeforeEach
	void create_the_use_case_with_a_fixed_clock() {
		createApiKey = new CreateApiKey(keys, Clock.fixed(NOW, ZoneOffset.UTC));
	}

	@Test
	void returns_an_active_key_of_the_owner_created_now() {
		NewApiKey created = createApiKey.execute(OWNER);

		assertThat(created.apiKey().owner()).isEqualTo(OWNER);
		assertThat(created.apiKey().createdAt()).isEqualTo(NOW);
		assertThat(created.apiKey().isActive()).isTrue();
	}

	@Test
	void stores_only_the_hash_of_the_key_it_returns() {
		NewApiKey created = createApiKey.execute(OWNER);

		ArgumentCaptor<ApiKey> stored = ArgumentCaptor.forClass(ApiKey.class);
		verify(keys).create(stored.capture());
		assertThat(stored.getValue()).isEqualTo(created.apiKey());
		assertThat(stored.getValue().hash()).isEqualTo(ApiKey.hashOf(created.key()));
	}

	@Test
	void a_second_key_does_not_revoke_the_first() {
		NewApiKey first = createApiKey.execute(OWNER);
		NewApiKey second = createApiKey.execute(OWNER);

		assertThat(second.key()).isNotEqualTo(first.key());
		verify(keys, never()).revoke(any(ApiKeyId.class), any(Instant.class));
	}

}
