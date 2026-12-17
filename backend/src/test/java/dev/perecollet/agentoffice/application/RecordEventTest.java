package dev.perecollet.agentoffice.application;

import static org.mockito.Mockito.verify;

import java.time.Instant;
import java.util.UUID;

import dev.perecollet.agentoffice.domain.model.HookEvent;
import dev.perecollet.agentoffice.domain.port.EventStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RecordEventTest {

	@Mock
	private EventStore events;

	@InjectMocks
	private RecordEvent recordEvent;

	@Test
	void passes_the_event_to_the_store() {
		HookEvent event = new HookEvent(UUID.randomUUID(), "Stop", Instant.now(), "session", "project", null, null,
				null, null, null, null, null, null);

		recordEvent.execute(event);

		verify(events).save(event);
	}

}
