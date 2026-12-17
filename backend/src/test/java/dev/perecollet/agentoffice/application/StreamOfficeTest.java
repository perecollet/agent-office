package dev.perecollet.agentoffice.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import dev.perecollet.agentoffice.domain.model.HookEvent;
import dev.perecollet.agentoffice.domain.model.OwnerId;
import dev.perecollet.agentoffice.domain.model.StoredEvent;
import dev.perecollet.agentoffice.domain.port.EventStore;
import dev.perecollet.agentoffice.domain.port.EventStream;
import dev.perecollet.agentoffice.domain.port.LiveUpdates;
import dev.perecollet.agentoffice.domain.port.SessionRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class StreamOfficeTest {

	private static final OwnerId OWNER = new OwnerId(UUID.randomUUID());

	@Mock
	private SessionRepository sessions;

	@Mock
	private EventStore events;

	@Mock
	private LiveUpdates liveUpdates;

	@Mock
	private EventStream stream;

	@Captor
	private ArgumentCaptor<Supplier<List<StoredEvent>>> newEvents;

	@InjectMocks
	private StreamOffice streamOffice;

	@Test
	void resumes_after_the_last_event_of_the_client_and_then_after_the_last_one_sent() {
		when(sessions.exists(OWNER, "session")).thenReturn(true);
		when(events.findAfter(OWNER, "session", 5)).thenReturn(List.of(stored(6), stored(8)));
		when(events.findAfter(OWNER, "session", 8)).thenReturn(List.of(), List.of(stored(9)));

		streamOffice.execute(OWNER, "session", 5, stream);

		verify(liveUpdates).subscribe(eq(OWNER), eq("session"), newEvents.capture(), eq(stream));
		assertThat(newEvents.getValue().get()).extracting(StoredEvent::sequence).containsExactly(6L, 8L);
		assertThat(newEvents.getValue().get()).isEmpty();
		assertThat(newEvents.getValue().get()).extracting(StoredEvent::sequence).containsExactly(9L);
	}

	@Test
	void fails_if_the_session_does_not_exist() {
		assertThatExceptionOfType(SessionNotFoundException.class)
			.isThrownBy(() -> streamOffice.execute(OWNER, "session", 0, stream));

		verifyNoInteractions(liveUpdates, stream);
	}

	private static StoredEvent stored(long sequence) {
		return new StoredEvent(sequence, new HookEvent(UUID.randomUUID(), "Stop", Instant.EPOCH, "session", "project",
				null, null, null, null, null, null, null, null));
	}

}
