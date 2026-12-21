package dev.perecollet.agentoffice.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.Base64;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;

class ApiKeyTest {

	private static final OwnerId OWNER = new OwnerId(UUID.randomUUID());
	private static final Instant NOW = Instant.parse("2026-12-21T08:00:00Z");

	@Test
	void a_generated_key_is_ao_and_43_characters_of_base64url() {
		assertThat(NewApiKey.generate(OWNER, NOW).key()).matches("^ao_[A-Za-z0-9_-]{43}$");
	}

	@Test
	void the_secret_part_is_256_bits() {
		String secret = NewApiKey.generate(OWNER, NOW).key().substring("ao_".length());

		assertThat(Base64.getUrlDecoder().decode(secret)).hasSize(32);
	}

	@Test
	void a_thousand_generated_keys_are_all_different() {
		Set<String> keys = new HashSet<>();
		Set<ApiKeyId> ids = new HashSet<>();
		for (int i = 0; i < 1000; i++) {
			NewApiKey generated = NewApiKey.generate(OWNER, NOW);
			keys.add(generated.key());
			ids.add(generated.apiKey().id());
		}

		assertThat(keys).hasSize(1000);
		assertThat(ids).hasSize(1000);
	}

	@Test
	void the_visible_prefix_is_the_first_11_characters() {
		NewApiKey generated = NewApiKey.generate(OWNER, NOW);

		assertThat(generated.apiKey().prefix()).hasSize(11).isEqualTo(generated.key().substring(0, 11));
	}

	@Test
	void the_hash_is_the_sha256_of_the_key_in_64_lowercase_hex_characters() {
		NewApiKey generated = NewApiKey.generate(OWNER, NOW);

		assertThat(generated.apiKey().hash()).matches("^[0-9a-f]{64}$").isEqualTo(ApiKey.hashOf(generated.key()));
	}

	@Test
	void hashes_a_known_value() {
		assertThat(ApiKey.hashOf("ao_test"))
			.isEqualTo("e6371e423f667ee9e0df0762ce6b83ed18e5a3008f9fb8f7d4fc71ae5a048270");
	}

	@Test
	void a_new_key_belongs_to_its_owner_and_is_active() {
		ApiKey key = NewApiKey.generate(OWNER, NOW).apiKey();

		assertThat(key.owner()).isEqualTo(OWNER);
		assertThat(key.createdAt()).isEqualTo(NOW);
		assertThat(key.revokedAt()).isNull();
		assertThat(key.isActive()).isTrue();
	}

	@Test
	void revoking_sets_the_date_and_the_key_is_no_longer_active() {
		Instant later = NOW.plusSeconds(60);

		ApiKey revoked = NewApiKey.generate(OWNER, NOW).apiKey().revoke(later);

		assertThat(revoked.revokedAt()).isEqualTo(later);
		assertThat(revoked.isActive()).isFalse();
	}

	@Test
	void revoking_twice_keeps_the_first_date() {
		ApiKey first = NewApiKey.generate(OWNER, NOW).apiKey().revoke(NOW.plusSeconds(60));

		ApiKey second = first.revoke(NOW.plusSeconds(120));

		assertThat(second).isEqualTo(first);
		assertThat(second.revokedAt()).isEqualTo(NOW.plusSeconds(60));
	}

	@Test
	void to_string_never_contains_the_key() {
		NewApiKey generated = NewApiKey.generate(OWNER, NOW);

		assertThat(generated.toString()).doesNotContain(generated.key())
			.doesNotContain(generated.key().substring("ao_".length()));
	}

	@Test
	void rejects_a_missing_field() {
		ApiKey valid = NewApiKey.generate(OWNER, NOW).apiKey();

		assertThatThrownBy(() -> new ApiKey(null, OWNER, valid.prefix(), valid.hash(), NOW, null))
			.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> new ApiKey(valid.id(), null, valid.prefix(), valid.hash(), NOW, null))
			.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> new ApiKey(valid.id(), OWNER, null, valid.hash(), NOW, null))
			.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> new ApiKey(valid.id(), OWNER, valid.prefix(), null, NOW, null))
			.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> new ApiKey(valid.id(), OWNER, valid.prefix(), valid.hash(), null, null))
			.isInstanceOf(IllegalArgumentException.class);
	}

}
