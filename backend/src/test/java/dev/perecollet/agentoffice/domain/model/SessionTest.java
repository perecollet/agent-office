package dev.perecollet.agentoffice.domain.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SessionTest {

	private static final Project PROJECT = new Project(OwnerId.SINGLE, "project");
	private static final Instant START = Instant.parse("2026-12-17T10:00:00.123Z");
	private static final Instant END = START.plusSeconds(60);
	private static final Instant RECEIVED = Instant.parse("2026-12-21T08:00:00Z");
	private static final IdleLimit LIMIT = new IdleLimit(Duration.ofHours(2));
	private static final Session ACTIVE = new Session(PROJECT, "session", SessionState.ACTIVE, START, null, RECEIVED);
	private static final Session ENDED = new Session(PROJECT, "session", SessionState.ENDED, START, END, RECEIVED);

	@Test
	void starts_active_with_any_event() {
		assertThat(Session.startedBy(event("Stop", START), PROJECT, RECEIVED)).isEqualTo(ACTIVE);
	}

	@Test
	void ends_with_session_end() {
		assertThat(ACTIVE.apply(event("SessionEnd", END), RECEIVED)).isEqualTo(ENDED);
	}

	@ParameterizedTest
	@ValueSource(strings = { "SessionStart", "Stop", "BrandNewEvent" })
	void stays_active_with_any_other_event(String type) {
		assertThat(ACTIVE.apply(event(type, END), RECEIVED)).isEqualTo(ACTIVE);
	}

	@Test
	void an_older_event_that_arrives_late_moves_the_start_back() {
		Instant earlier = START.minusMillis(1);

		assertThat(ACTIVE.apply(event("SessionStart", earlier), RECEIVED).startedAt()).isEqualTo(earlier);
		assertThat(ENDED.apply(event("Stop", earlier), RECEIVED))
			.isEqualTo(new Session(PROJECT, "session", SessionState.ENDED, earlier, END, RECEIVED));
	}

	@Test
	void a_session_start_after_the_end_reopens_it() {
		assertThat(ENDED.apply(event("SessionStart", END.plusMillis(1)), RECEIVED)).isEqualTo(ACTIVE);
	}

	@Test
	void a_late_session_start_or_any_other_event_does_not_reopen_it() {
		assertThat(ENDED.apply(event("SessionStart", END), RECEIVED)).isEqualTo(ENDED);
		assertThat(ENDED.apply(event("Stop", END.plusMillis(1)), RECEIVED)).isEqualTo(ENDED);
	}

	@Test
	void keeps_the_latest_end() {
		assertThat(ENDED.apply(event("SessionEnd", END.minusMillis(1)), RECEIVED)).isEqualTo(ENDED);
		assertThat(ENDED.apply(event("SessionEnd", END.plusMillis(1)), RECEIVED).endedAt())
			.isEqualTo(END.plusMillis(1));
	}

	@Test
	void is_active_when_it_received_an_event_exactly_at_the_limit() {
		assertThat(ACTIVE.isActive(RECEIVED.plus(LIMIT.value()), LIMIT)).isTrue();
		assertThat(ACTIVE.isActive(RECEIVED, LIMIT)).isTrue();
	}

	@Test
	void is_idle_one_millisecond_after_the_limit() {
		assertThat(ACTIVE.isActive(RECEIVED.plus(LIMIT.value()).plusMillis(1), LIMIT)).isFalse();
	}

	@Test
	void an_ended_session_is_never_active_even_if_it_just_received_an_event() {
		assertThat(ENDED.isActive(RECEIVED, LIMIT)).isFalse();
	}

	@Test
	void a_session_reopened_by_session_start_is_active() {
		Instant later = RECEIVED.plusSeconds(30);

		Session reopened = ENDED.apply(event("SessionStart", END.plusMillis(1)), later);

		assertThat(reopened.isActive(later, LIMIT)).isTrue();
		assertThat(reopened.lastEventReceivedAt()).isEqualTo(later);
	}

	@Test
	void an_event_moves_the_reception_time_forward() {
		Instant later = RECEIVED.plusSeconds(30);

		assertThat(ACTIVE.apply(event("Stop", END), later).lastEventReceivedAt()).isEqualTo(later);
	}

	@Test
	void an_earlier_reception_time_does_not_move_it_back() {
		assertThat(ACTIVE.apply(event("Stop", END), RECEIVED.minusSeconds(1)).lastEventReceivedAt())
			.isEqualTo(RECEIVED);
	}

	@Test
	void a_late_event_with_an_old_occurred_at_still_refreshes_the_reception_time() {
		Instant later = RECEIVED.plus(LIMIT.value()).plusSeconds(1);

		Session refreshed = ACTIVE.apply(event("Stop", START.minusSeconds(3600)), later);

		assertThat(ACTIVE.isActive(later, LIMIT)).isFalse();
		assertThat(refreshed.isActive(later, LIMIT)).isTrue();
	}

	private static HookEvent event(String type, Instant occurredAt) {
		return new HookEvent(UUID.randomUUID(), type, occurredAt, "session", "project", null, null, null, null, null,
				null, null, null);
	}

}
