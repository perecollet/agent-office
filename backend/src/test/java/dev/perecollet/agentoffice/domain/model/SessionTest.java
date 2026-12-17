package dev.perecollet.agentoffice.domain.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SessionTest {

	private static final Project PROJECT = new Project(OwnerId.SINGLE, "project");
	private static final Instant START = Instant.parse("2026-12-17T10:00:00.123Z");
	private static final Instant END = START.plusSeconds(60);
	private static final Session ACTIVE = new Session(PROJECT, "session", SessionState.ACTIVE, START, null);
	private static final Session ENDED = new Session(PROJECT, "session", SessionState.ENDED, START, END);

	@Test
	void starts_active_with_any_event() {
		assertThat(Session.startedBy(event("Stop", START), PROJECT)).isEqualTo(ACTIVE);
	}

	@Test
	void ends_with_session_end() {
		assertThat(ACTIVE.apply(event("SessionEnd", END))).isEqualTo(ENDED);
	}

	@ParameterizedTest
	@ValueSource(strings = { "SessionStart", "Stop", "BrandNewEvent" })
	void stays_active_with_any_other_event(String type) {
		assertThat(ACTIVE.apply(event(type, END))).isEqualTo(ACTIVE);
	}

	@Test
	void an_older_event_that_arrives_late_moves_the_start_back() {
		Instant earlier = START.minusMillis(1);

		assertThat(ACTIVE.apply(event("SessionStart", earlier)).startedAt()).isEqualTo(earlier);
		assertThat(ENDED.apply(event("Stop", earlier)))
			.isEqualTo(new Session(PROJECT, "session", SessionState.ENDED, earlier, END));
	}

	@Test
	void a_session_start_after_the_end_reopens_it() {
		assertThat(ENDED.apply(event("SessionStart", END.plusMillis(1)))).isEqualTo(ACTIVE);
	}

	@Test
	void a_late_session_start_or_any_other_event_does_not_reopen_it() {
		assertThat(ENDED.apply(event("SessionStart", END))).isEqualTo(ENDED);
		assertThat(ENDED.apply(event("Stop", END.plusMillis(1)))).isEqualTo(ENDED);
	}

	@Test
	void keeps_the_latest_end() {
		assertThat(ENDED.apply(event("SessionEnd", END.minusMillis(1)))).isEqualTo(ENDED);
		assertThat(ENDED.apply(event("SessionEnd", END.plusMillis(1))).endedAt()).isEqualTo(END.plusMillis(1));
	}

	private static HookEvent event(String type, Instant occurredAt) {
		return new HookEvent(UUID.randomUUID(), type, occurredAt, "session", "project", null, null, null, null, null,
				null, null, null);
	}

}
