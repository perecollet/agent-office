package dev.perecollet.agentoffice.infrastructure.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicLong;

import dev.perecollet.agentoffice.IntegrationTest;
import dev.perecollet.agentoffice.application.LogIn;
import dev.perecollet.agentoffice.application.RecordEvent;
import dev.perecollet.agentoffice.domain.model.HookEvent;
import dev.perecollet.agentoffice.domain.model.OwnerId;
import dev.perecollet.agentoffice.domain.model.User;
import dev.perecollet.agentoffice.domain.port.EventStore;
import dev.perecollet.agentoffice.domain.port.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

/** The database is shared with the other tests: each test frees the owner of the first login before it starts. */
@IntegrationTest
class UserPersistenceTest {

	private static final AtomicLong GITHUB_IDS = new AtomicLong(1_000_000_000L + System.nanoTime() % 1_000_000L);

	@Autowired
	private UserRepository users;

	@Autowired
	private LogIn logIn;

	@Autowired
	private RecordEvent recordEvent;

	@Autowired
	private EventStore events;

	@Autowired
	private JdbcTemplate jdbc;

	@BeforeEach
	void free_the_first_owner() {
		jdbc.update("update users set github_id = null, login = null where id = ?", OwnerId.SINGLE.value());
	}

	@Test
	void stores_a_user_and_finds_it_by_the_github_id_even_if_the_login_changes() {
		long githubId = GITHUB_IDS.incrementAndGet();
		User alice = new User(new OwnerId(UUID.randomUUID()), githubId, "alice");

		assertThat(users.findByGithubId(githubId)).isEmpty();
		assertThat(users.create(alice)).isEqualTo(alice);
		users.updateLogin(alice.id(), "alicia");

		assertThat(users.findByGithubId(githubId)).contains(new User(alice.id(), githubId, "alicia"));
	}

	@Test
	void finds_a_user_by_its_id() {
		User alice = users.create(new User(new OwnerId(UUID.randomUUID()), GITHUB_IDS.incrementAndGet(), "alice"));

		assertThat(users.findById(alice.id())).contains(alice);
		assertThat(users.findById(new OwnerId(UUID.randomUUID()))).isEmpty();
	}

	@Test
	void the_first_owner_is_not_a_user_until_somebody_claims_it() {
		assertThat(users.findById(OwnerId.SINGLE)).isEmpty();

		long githubId = GITHUB_IDS.incrementAndGet();
		users.claimSingleOwner(githubId, "alice");

		assertThat(users.findById(OwnerId.SINGLE)).contains(new User(OwnerId.SINGLE, githubId, "alice"));
	}

	@Test
	void creating_a_github_id_that_exists_returns_the_stored_user() {
		long githubId = GITHUB_IDS.incrementAndGet();
		User first = users.create(new User(new OwnerId(UUID.randomUUID()), githubId, "alice"));

		User second = users.create(new User(new OwnerId(UUID.randomUUID()), githubId, "alice"));

		assertThat(second).isEqualTo(first);
	}

	@Test
	void the_first_owner_can_be_claimed_only_once() {
		long first = GITHUB_IDS.incrementAndGet();
		long second = GITHUB_IDS.incrementAndGet();

		assertThat(users.claimSingleOwner(first, "alice")).isTrue();
		assertThat(users.claimSingleOwner(second, "bob")).isFalse();

		assertThat(users.findByGithubId(first)).contains(new User(OwnerId.SINGLE, first, "alice"));
		assertThat(users.findByGithubId(second)).isEmpty();
	}

	@Test
	void a_project_needs_an_owner_that_is_a_user() {
		assertThatThrownBy(() -> jdbc.update("insert into projects (owner_id, name) values (?, 'project')",
				UUID.randomUUID())).isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void the_first_user_keeps_what_was_recorded_before_the_first_login() {
		String session = UUID.randomUUID().toString();
		recordEvent.execute(OwnerId.SINGLE, new HookEvent(UUID.randomUUID(), "Stop", Instant.now(), session, "project",
				null, null, null, null, null, null, null, null));

		User user = logIn.execute(GITHUB_IDS.incrementAndGet(), "alice");

		assertThat(user.id()).isEqualTo(OwnerId.SINGLE);
		assertThat(events.findBySession(user.id(), session)).hasSize(1);
	}

	@Test
	void two_first_logins_at_the_same_time_give_the_first_owner_to_only_one_user() throws Exception {
		try (ExecutorService threads = Executors.newFixedThreadPool(4)) {
			for (int round = 0; round < 20; round++) {
				free_the_first_owner();
				long a = GITHUB_IDS.incrementAndGet();
				long b = GITHUB_IDS.incrementAndGet();
				CyclicBarrier together = new CyclicBarrier(4);
				List<Future<User>> logins = new ArrayList<>();
				for (long githubId : new long[] { a, b, a, b }) {
					logins.add(threads.submit(() -> {
						together.await();
						return logIn.execute(githubId, "alice");
					}));
				}

				User firstA = logins.get(0).get();
				User firstB = logins.get(1).get();

				assertThat(logins.get(2).get()).isEqualTo(firstA);
				assertThat(logins.get(3).get()).isEqualTo(firstB);
				assertThat(firstA.id()).isNotEqualTo(firstB.id());
				assertThat(List.of(firstA.id(), firstB.id())).containsOnlyOnce(OwnerId.SINGLE);
			}
		}
	}

}
