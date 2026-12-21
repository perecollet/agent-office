package dev.perecollet.agentoffice.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import dev.perecollet.agentoffice.domain.model.HookEvent;
import dev.perecollet.agentoffice.domain.model.OwnerId;
import dev.perecollet.agentoffice.domain.model.Project;
import dev.perecollet.agentoffice.domain.model.Session;
import dev.perecollet.agentoffice.domain.port.EventStore;
import dev.perecollet.agentoffice.domain.port.LiveUpdates;
import dev.perecollet.agentoffice.domain.port.ProjectRepository;
import dev.perecollet.agentoffice.domain.port.SessionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RecordEventTest {

	private static final OwnerId OWNER = new OwnerId(UUID.randomUUID());
	private static final Project PROJECT = new Project(OWNER, "project");
	private static final HookEvent STOP = event("Stop");
	private static final HookEvent SESSION_END = event("SessionEnd");
	private static final Instant RECEIVED = Instant.parse("2026-12-21T08:00:00Z");
	private static final Session CREATED = Session.startedBy(STOP, PROJECT, RECEIVED);
	private static final Session SESSION = Session.startedBy(STOP, PROJECT, RECEIVED.minusSeconds(60));

	@Mock
	private ProjectRepository projects;

	@Mock
	private SessionRepository sessions;

	@Mock
	private EventStore events;

	@Mock
	private LiveUpdates liveUpdates;

	private RecordEvent recordEvent;

	@BeforeEach
	void create_the_use_case_with_a_fixed_clock() {
		recordEvent = new RecordEvent(projects, sessions, events, liveUpdates, Clock.fixed(RECEIVED, ZoneOffset.UTC));
	}

	@Test
	void creates_the_project_and_the_session_before_storing_the_first_event() {
		when(sessions.findForUpdate(OWNER, "session")).thenReturn(Optional.empty());
		when(projects.find(OWNER, "project")).thenReturn(Optional.empty());
		when(sessions.create(CREATED)).thenReturn(CREATED);

		recordEvent.execute(OWNER, STOP);

		InOrder order = inOrder(projects, sessions, events);
		order.verify(projects).create(PROJECT);
		order.verify(sessions).create(CREATED);
		order.verify(events).save(OWNER, STOP);
	}

	@Test
	void reuses_the_project_for_a_new_session() {
		when(sessions.findForUpdate(OWNER, "session")).thenReturn(Optional.empty());
		when(projects.find(OWNER, "project")).thenReturn(Optional.of(PROJECT));
		when(sessions.create(CREATED)).thenReturn(CREATED);

		recordEvent.execute(OWNER, STOP);

		verify(projects, never()).create(any());
		verify(sessions).create(CREATED);
		verify(events).save(OWNER, STOP);
	}

	@Test
	void reuses_the_session() {
		when(sessions.findForUpdate(OWNER, "session")).thenReturn(Optional.of(SESSION));
		when(events.save(OWNER, STOP)).thenReturn(true);

		recordEvent.execute(OWNER, STOP);

		verifyNoInteractions(projects);
		verify(events).save(OWNER, STOP);
		verify(sessions, never()).create(any());
		verify(sessions).update(SESSION.apply(STOP, RECEIVED));
	}

	@Test
	void an_event_of_an_existing_session_stores_the_reception_time() {
		when(sessions.findForUpdate(OWNER, "session")).thenReturn(Optional.of(SESSION));
		when(events.save(OWNER, STOP)).thenReturn(true);

		recordEvent.execute(OWNER, STOP);

		ArgumentCaptor<Session> updated = ArgumentCaptor.forClass(Session.class);
		verify(sessions).update(updated.capture());
		assertThat(updated.getValue().lastEventReceivedAt()).isEqualTo(RECEIVED);
	}

	@Test
	void tells_the_open_streams_about_a_new_event() {
		when(sessions.findForUpdate(OWNER, "session")).thenReturn(Optional.of(SESSION));
		when(events.save(OWNER, STOP)).thenReturn(true);

		recordEvent.execute(OWNER, STOP);

		verify(liveUpdates).publish(OWNER, "session");
	}

	@Test
	void updates_the_session_when_it_ends() {
		when(sessions.findForUpdate(OWNER, "session")).thenReturn(Optional.of(SESSION));
		when(events.save(OWNER, SESSION_END)).thenReturn(true);

		recordEvent.execute(OWNER, SESSION_END);

		verify(sessions).update(SESSION.apply(SESSION_END, RECEIVED));
	}

	@Test
	void a_repeated_event_changes_nothing_and_is_not_published() {
		when(sessions.findForUpdate(OWNER, "session")).thenReturn(Optional.of(SESSION));
		when(events.save(OWNER, SESSION_END)).thenReturn(false);

		recordEvent.execute(OWNER, SESSION_END);

		verify(sessions, never()).update(any());
		verifyNoInteractions(liveUpdates);
	}

	private static HookEvent event(String type) {
		return new HookEvent(UUID.randomUUID(), type, Instant.parse("2026-12-17T10:00:00.123Z"), "session", "project",
				null, null, null, null, null, null, null, null);
	}

}
