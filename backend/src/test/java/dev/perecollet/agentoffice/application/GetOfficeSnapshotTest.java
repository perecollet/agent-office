package dev.perecollet.agentoffice.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import dev.perecollet.agentoffice.domain.model.HookEvent;
import dev.perecollet.agentoffice.domain.model.OwnerId;
import dev.perecollet.agentoffice.domain.model.StoredEvent;
import dev.perecollet.agentoffice.domain.port.EventStore;
import dev.perecollet.agentoffice.domain.port.SessionRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class GetOfficeSnapshotTest {

	private static final OwnerId OWNER = new OwnerId(UUID.randomUUID());

	@Mock
	private SessionRepository sessions;

	@Mock
	private EventStore events;

	@InjectMocks
	private GetOfficeSnapshot getOfficeSnapshot;

	@Test
	void returns_the_events_of_the_session() {
		StoredEvent event = new StoredEvent(7, new HookEvent(UUID.randomUUID(), "Stop", Instant.EPOCH, "session",
				"project", null, null, null, null, null, null, null, null));
		when(sessions.exists(OWNER, "session")).thenReturn(true);
		when(events.findBySession(OWNER, "session")).thenReturn(List.of(event));

		assertThat(getOfficeSnapshot.execute(OWNER, "session")).containsExactly(event);
	}

	@Test
	void fails_if_the_session_does_not_exist() {
		assertThatExceptionOfType(SessionNotFoundException.class)
			.isThrownBy(() -> getOfficeSnapshot.execute(OWNER, "session"));
	}

}
