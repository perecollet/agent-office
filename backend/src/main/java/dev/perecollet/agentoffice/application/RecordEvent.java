package dev.perecollet.agentoffice.application;

import dev.perecollet.agentoffice.domain.model.HookEvent;
import dev.perecollet.agentoffice.domain.port.EventStore;
import org.springframework.stereotype.Service;

@Service
public class RecordEvent {

	private final EventStore events;

	public RecordEvent(EventStore events) {
		this.events = events;
	}

	public void execute(HookEvent event) {
		events.save(event);
	}

}
