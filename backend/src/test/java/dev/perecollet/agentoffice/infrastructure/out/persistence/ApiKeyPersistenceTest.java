package dev.perecollet.agentoffice.infrastructure.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import dev.perecollet.agentoffice.IntegrationTest;
import dev.perecollet.agentoffice.domain.model.ApiKey;
import dev.perecollet.agentoffice.domain.model.ApiKeyId;
import dev.perecollet.agentoffice.domain.model.NewApiKey;
import dev.perecollet.agentoffice.domain.model.OwnerId;
import dev.perecollet.agentoffice.domain.model.User;
import dev.perecollet.agentoffice.domain.port.ApiKeyRepository;
import dev.perecollet.agentoffice.domain.port.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

@IntegrationTest
class ApiKeyPersistenceTest {

	private static final AtomicLong GITHUB_IDS = new AtomicLong(2_000_000_000L + System.nanoTime() % 1_000_000L);

	/** Postgres keeps microseconds. */
	private static final Instant NOW = Instant.now().truncatedTo(ChronoUnit.MICROS);

	@Autowired
	private ApiKeyRepository keys;

	@Autowired
	private UserRepository users;

	@Autowired
	private JdbcTemplate jdbc;

	private OwnerId owner;

	private OwnerId other;

	@BeforeEach
	void create_two_users() {
		owner = users.create(new User(new OwnerId(UUID.randomUUID()), GITHUB_IDS.incrementAndGet(), "alice")).id();
		other = users.create(new User(new OwnerId(UUID.randomUUID()), GITHUB_IDS.incrementAndGet(), "bob")).id();
	}

	@Test
	void stores_a_key_and_finds_it_by_its_owner_and_id() {
		ApiKey key = newKey(owner, NOW);

		keys.create(key);

		assertThat(keys.find(owner, key.id())).contains(key);
	}

	@Test
	void another_owner_does_not_find_the_key() {
		ApiKey key = newKey(owner, NOW);
		keys.create(key);

		assertThat(keys.find(other, key.id())).isEmpty();
		assertThat(keys.find(owner, new ApiKeyId(UUID.randomUUID()))).isEmpty();
	}

	@Test
	void lists_the_keys_of_the_owner_newest_first_and_not_those_of_others() {
		ApiKey oldest = newKey(owner, NOW.minusSeconds(120));
		ApiKey newest = newKey(owner, NOW);
		ApiKey middle = newKey(owner, NOW.minusSeconds(60));
		ApiKey foreign = newKey(other, NOW.minusSeconds(30));
		for (ApiKey key : new ApiKey[] { oldest, newest, foreign, middle }) {
			keys.create(key);
		}

		assertThat(keys.findAll(owner)).containsExactly(newest, middle, oldest);
		assertThat(keys.findAll(other)).containsExactly(foreign);
	}

	@Test
	void finds_a_key_by_its_hash() {
		ApiKey key = newKey(owner, NOW);
		keys.create(key);

		assertThat(keys.findByHash(key.hash())).contains(key);
		assertThat(keys.findByHash(ApiKey.hashOf("ao_unknown"))).isEmpty();
	}

	@Test
	void revoking_sets_the_date_and_keeps_the_row() {
		ApiKey key = newKey(owner, NOW);
		keys.create(key);

		keys.revoke(key.id(), NOW.plusSeconds(60));

		assertThat(keys.find(owner, key.id())).contains(key.revoke(NOW.plusSeconds(60)));
		assertThat(keys.findByHash(key.hash())).map(ApiKey::revokedAt).contains(NOW.plusSeconds(60));
		assertThat(keys.findAll(owner)).hasSize(1);
	}

	@Test
	void revoking_twice_keeps_the_first_date() {
		ApiKey key = newKey(owner, NOW);
		keys.create(key);

		keys.revoke(key.id(), NOW.plusSeconds(60));
		keys.revoke(key.id(), NOW.plusSeconds(120));

		assertThat(keys.find(owner, key.id())).map(ApiKey::revokedAt).contains(NOW.plusSeconds(60));
	}

	@Test
	void a_user_can_have_several_active_keys() {
		ApiKey first = newKey(owner, NOW);
		ApiKey second = newKey(owner, NOW.plusSeconds(1));
		keys.create(first);
		keys.create(second);

		assertThat(keys.findAll(owner)).containsExactly(second, first).allMatch(ApiKey::isActive);
	}

	@Test
	void the_table_has_no_trace_of_the_full_key() {
		NewApiKey created = NewApiKey.generate(owner, NOW);
		keys.create(created.apiKey());

		String table = jdbc.queryForObject("select string_agg(t::text, '') from api_keys t", String.class);

		assertThat(table).contains(created.apiKey().prefix()).contains(created.apiKey().hash())
			.doesNotContain(created.key()).doesNotContain(created.key().substring("ao_".length()));
	}

	private static ApiKey newKey(OwnerId owner, Instant createdAt) {
		return NewApiKey.generate(owner, createdAt).apiKey();
	}

}
