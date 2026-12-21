package dev.perecollet.agentoffice.infrastructure.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import dev.perecollet.agentoffice.IntegrationTest;
import dev.perecollet.agentoffice.application.ListSessions;
import dev.perecollet.agentoffice.application.RecordEvent;
import dev.perecollet.agentoffice.domain.model.HookEvent;
import dev.perecollet.agentoffice.domain.model.OwnerId;
import dev.perecollet.agentoffice.domain.model.Project;
import dev.perecollet.agentoffice.domain.model.Session;
import dev.perecollet.agentoffice.domain.model.SessionState;
import dev.perecollet.agentoffice.domain.model.StoredEvent;
import dev.perecollet.agentoffice.domain.model.ToolUse;
import dev.perecollet.agentoffice.domain.port.EventStore;
import dev.perecollet.agentoffice.domain.port.ProjectRepository;
import dev.perecollet.agentoffice.domain.port.SessionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/** The database is shared with the other tests, so each test has its own owner, who must be a user. */
@IntegrationTest
class EventPersistenceTest {

	private static final Instant TIME = Instant.parse("2026-12-17T10:00:00.123Z");

	private static final Instant RECEIVED = Instant.parse("2026-12-21T08:00:00.123456Z");

	private final OwnerId owner = new OwnerId(UUID.randomUUID());

	@Autowired
	private RecordEvent recordEvent;

	@Autowired
	private ListSessions listSessions;

	@Autowired
	private ProjectRepository projects;

	@Autowired
	private SessionRepository sessions;

	@Autowired
	private EventStore events;

	@Autowired
	private JdbcTemplate jdbc;

	@BeforeEach
	void create_the_owner() {
		addUser(owner);
	}

	@Test
	void reads_back_an_event_with_all_its_fields() {
		HookEvent event = new HookEvent(UUID.randomUUID(), "BrandNewEvent", TIME, "session", "project", "a1",
				"Explore", new ToolUse("Bash", "toolu_1", "/a.txt", "ls 🏢", "List", "Plan", 9L, false), "startup",
				"model", "other", "auto", "idle");

		recordEvent.execute(owner, event);

		assertThat(stored("session")).containsExactly(event);
		assertThat(jdbc.queryForObject(
				"select to_char(occurred_at at time zone 'UTC', 'YYYY-MM-DD HH24:MI:SS.US') from events where event_id = ?",
				String.class, event.id()))
			.isEqualTo("2026-12-17 10:00:00.123000");
	}

	@Test
	void reads_events_in_the_order_they_occurred_and_numbers_them_in_arrival_order() {
		HookEvent last = event("Stop", TIME.plusMillis(2));
		HookEvent first = event("SessionStart", TIME);
		HookEvent middle = event("PreToolUse", TIME.plusMillis(1));
		List.of(last, first, middle).forEach(event -> recordEvent.execute(owner, event));

		List<StoredEvent> found = events.findBySession(owner, "session");

		assertThat(found).extracting(StoredEvent::event).containsExactly(first, middle, last);
		assertThat(found.get(2).sequence()).isLessThan(found.get(0).sequence());
		assertThat(found.get(0).sequence()).isLessThan(found.get(1).sequence());
	}

	@Test
	void reads_the_events_after_a_sequence_number_in_arrival_order() {
		HookEvent first = event("SessionStart", TIME);
		HookEvent second = event("Stop", TIME.plusMillis(2));
		HookEvent late = event("PreToolUse", TIME.minusMillis(1));
		List.of(first, second, late).forEach(event -> recordEvent.execute(owner, event));
		recordEvent.execute(owner, event("other", "Stop", TIME));

		List<StoredEvent> all = events.findAfter(owner, "session", 0);

		assertThat(all).extracting(StoredEvent::event).containsExactly(first, second, late);
		assertThat(all).extracting(StoredEvent::sequence).isSorted();
		assertThat(events.findAfter(owner, "session", all.get(0).sequence())).containsExactly(all.get(1), all.get(2));
		assertThat(events.findAfter(owner, "session", all.get(2).sequence())).isEmpty();
	}

	@Test
	void lists_the_sessions_by_their_start_with_the_newest_first() {
		recordEvent.execute(owner, event("middle", "Stop", TIME.plusMillis(1)));
		recordEvent.execute(owner, event("newest", "Stop", TIME.plusMillis(2)));
		recordEvent.execute(owner, event("oldest", "Stop", TIME));

		assertThat(sessions.findAll(owner)).extracting(Session::id).containsExactly("newest", "middle", "oldest");
		assertThat(sessions.exists(owner, "middle")).isTrue();
		assertThat(sessions.exists(owner, "unknown")).isFalse();
	}

	@Test
	void does_not_list_a_session_with_only_session_end_events() {
		HookEvent first = event("SessionEnd", TIME);
		HookEvent second = event("SessionEnd", TIME.plusMillis(1));
		recordEvent.execute(owner, first);
		recordEvent.execute(owner, second);

		assertThat(sessions.findAll(owner)).isEmpty();
		assertThat(stored("session")).containsExactly(first, second);
	}

	@Test
	void lists_a_session_as_ended_when_its_session_end_arrived_first() {
		recordEvent.execute(owner, event("SessionEnd", TIME));
		assertThat(sessions.findAll(owner)).isEmpty();

		recordEvent.execute(owner, event("UserPromptSubmit", TIME.minusMillis(1)));

		assertThat(sessions.findAll(owner))
			.usingRecursiveFieldByFieldElementComparatorIgnoringFields("lastEventReceivedAt")
			.containsExactly(new Session(new Project(owner, "project"), "session", SessionState.ENDED,
					TIME.minusMillis(1), TIME, null));
	}

	@Test
	void lists_a_session_without_session_start() {
		recordEvent.execute(owner, event("UserPromptSubmit", TIME));
		recordEvent.execute(owner, event("SessionEnd", TIME.plusMillis(1)));

		assertThat(sessions.findAll(owner)).extracting(Session::id).containsExactly("session");
	}

	@Test
	void stores_a_repeated_event_once() {
		HookEvent event = event("Stop", TIME);

		recordEvent.execute(owner, event);
		recordEvent.execute(owner, event);

		assertThat(stored("session")).containsExactly(event);
	}

	@Test
	void creates_the_project_and_the_session_once() {
		recordEvent.execute(owner, event("Stop", TIME));
		recordEvent.execute(owner, event("SessionEnd", TIME.plusMillis(1)));

		assertThat(count("projects")).isEqualTo(1);
		assertThat(count("sessions")).isEqualTo(1);
		assertThat(sessions.findForUpdate(owner, "session")).get()
			.usingRecursiveComparison()
			.ignoringFields("lastEventReceivedAt")
			.isEqualTo(new Session(new Project(owner, "project"), "session", SessionState.ENDED, TIME,
					TIME.plusMillis(1), null));
	}

	@Test
	void creating_what_already_exists_keeps_the_stored_data() {
		Project project = new Project(owner, "project");
		Session session = Session.startedBy(event("Stop", TIME), project, RECEIVED);
		projects.create(project);
		projects.create(project);
		sessions.create(session);

		Session second = sessions
			.create(Session.startedBy(event("Stop", TIME.plusMillis(1)), project, RECEIVED.plusSeconds(1)));

		assertThat(second).isEqualTo(session);
		assertThat(count("projects")).isEqualTo(1);
	}

	@Test
	void separates_the_data_of_each_owner() {
		OwnerId other = new OwnerId(UUID.randomUUID());
		addUser(other);
		HookEvent event = event("Stop", TIME);
		recordEvent.execute(owner, event);

		assertThat(projects.find(owner, "project")).isPresent();
		assertThat(projects.find(other, "project")).isEmpty();
		assertThat(sessions.findForUpdate(other, "session")).isEmpty();
		assertThat(events.findBySession(other, "session")).isEmpty();
		assertThat(events.findAfter(other, "session", 0)).isEmpty();
		assertThat(sessions.findAll(other)).isEmpty();
		assertThat(sessions.exists(other, "session")).isFalse();

		// Even with the same session and event ids.
		recordEvent.execute(other, event);
		assertThat(events.findBySession(other, "session")).extracting(StoredEvent::event).containsExactly(event);
		assertThat(stored("session")).containsExactly(event);
	}

	@Test
	void accepts_parallel_and_repeated_events_of_a_new_session() throws Exception {
		List<HookEvent> sent = IntStream.range(0, 16).mapToObj(i -> event("PreToolUse", TIME.plusMillis(i))).toList();
		List<Callable<Void>> calls = sent.stream().flatMap(event -> Stream.of(event, event)).<Callable<Void>>map(event -> () -> {
			recordEvent.execute(owner, event);
			return null;
		}).toList();

		try (ExecutorService threads = Executors.newFixedThreadPool(8)) {
			for (Future<Void> call : threads.invokeAll(calls)) {
				call.get(); // throws if the event failed
			}
		}

		assertThat(stored("session")).containsExactlyElementsOf(sent);
		assertThat(count("sessions")).isEqualTo(1);
		assertThat(sessions.findForUpdate(owner, "session")).get().extracting(Session::startedAt).isEqualTo(TIME);
	}

	@Test
	void stores_the_time_the_server_received_the_event_and_not_when_it_occurred() {
		recordEvent.execute(owner, event("Stop", TIME));

		assertThat(receivedAt("session")).isBetween(Instant.now().minusSeconds(30), Instant.now().plusSeconds(1));
		assertThat(sessions.findForUpdate(owner, "session")).get()
			.extracting(Session::lastEventReceivedAt)
			.isEqualTo(receivedAt("session"));
	}

	@Test
	void lists_an_active_session_and_not_an_ended_one() {
		recordEvent.execute(owner, event("active", "SessionStart", TIME));
		recordEvent.execute(owner, event("ended", "SessionStart", TIME));
		recordEvent.execute(owner, event("ended", "SessionEnd", TIME.plusMillis(1)));

		assertThat(listSessions.execute(owner)).extracting(Session::id).containsExactly("active");
	}

	@Test
	void does_not_list_an_idle_session() {
		recordEvent.execute(owner, event("idle", "SessionStart", TIME));
		recordEvent.execute(owner, event("busy", "SessionStart", TIME));
		makeIdle("idle");

		assertThat(listSessions.execute(owner)).extracting(Session::id).containsExactly("busy");
	}

	@Test
	void lists_a_session_resumed_after_it_ended() {
		recordEvent.execute(owner, event("SessionStart", TIME));
		recordEvent.execute(owner, event("SessionEnd", TIME.plusMillis(1)));
		assertThat(listSessions.execute(owner)).isEmpty();

		recordEvent.execute(owner, event("SessionStart", TIME.plusMillis(2)));

		assertThat(listSessions.execute(owner)).extracting(Session::id).containsExactly("session");
	}

	@Test
	void lists_an_idle_session_again_with_its_next_event() {
		recordEvent.execute(owner, event("SessionStart", TIME));
		makeIdle("session");
		assertThat(listSessions.execute(owner)).isEmpty();

		recordEvent.execute(owner, event("UserPromptSubmit", TIME.plusMillis(1)));

		assertThat(listSessions.execute(owner)).extracting(Session::id).containsExactly("session");
	}

	@Test
	void lists_an_idle_session_that_receives_a_late_event_with_an_old_occurred_at() {
		recordEvent.execute(owner, event("SessionStart", TIME));
		makeIdle("session");

		recordEvent.execute(owner, event("Stop", TIME.minusSeconds(3600)));

		assertThat(listSessions.execute(owner)).extracting(Session::id).containsExactly("session");
	}

	@Test
	void does_not_list_a_session_whose_end_arrived_before_an_older_event() {
		recordEvent.execute(owner, event("SessionEnd", TIME.plusSeconds(5)));
		recordEvent.execute(owner, event("UserPromptSubmit", TIME));

		assertThat(listSessions.execute(owner)).isEmpty();
	}

	@Test
	void keeps_the_events_of_the_sessions_that_leave_the_list() {
		HookEvent start = event("ended", "SessionStart", TIME);
		HookEvent end = event("ended", "SessionEnd", TIME.plusMillis(1));
		HookEvent idle = event("idle", "SessionStart", TIME);
		List.of(start, end, idle).forEach(event -> recordEvent.execute(owner, event));
		makeIdle("idle");

		assertThat(listSessions.execute(owner)).isEmpty();
		assertThat(events.findBySession(owner, "ended")).extracting(StoredEvent::event).containsExactly(start, end);
		assertThat(events.findAfter(owner, "ended", 0)).extracting(StoredEvent::event).containsExactly(start, end);
		assertThat(events.findBySession(owner, "idle")).extracting(StoredEvent::event).containsExactly(idle);
		assertThat(events.findAfter(owner, "idle", 0)).extracting(StoredEvent::event).containsExactly(idle);
	}

	private void makeIdle(String sessionId) {
		Instant old = Instant.now().minus(Duration.ofHours(3));
		jdbc.update("update sessions set last_event_received_at = ? where owner_id = ? and claude_session_id = ?",
				Timestamp.from(old), owner.value(), sessionId);
	}

	private Instant receivedAt(String sessionId) {
		return jdbc
			.queryForObject("select last_event_received_at from sessions where owner_id = ? and claude_session_id = ?",
					Timestamp.class, owner.value(), sessionId)
			.toInstant();
	}

	private void addUser(OwnerId user) {
		jdbc.update("insert into users (id) values (?)", user.value());
	}

	private List<HookEvent> stored(String sessionId) {
		return events.findBySession(owner, sessionId).stream().map(StoredEvent::event).toList();
	}

	private Long count(String table) {
		return jdbc.queryForObject("select count(*) from " + table + " where owner_id = ?", Long.class, owner.value());
	}

	private static HookEvent event(String type, Instant occurredAt) {
		return event("session", type, occurredAt);
	}

	private static HookEvent event(String sessionId, String type, Instant occurredAt) {
		return new HookEvent(UUID.randomUUID(), type, occurredAt, sessionId, "project", null, null, null, null, null,
				null, null, null);
	}

}
