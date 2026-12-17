package dev.perecollet.agentoffice.application;

import dev.perecollet.agentoffice.domain.model.HookEvent;
import dev.perecollet.agentoffice.domain.model.OwnerId;
import dev.perecollet.agentoffice.domain.model.Project;
import dev.perecollet.agentoffice.domain.model.Session;
import dev.perecollet.agentoffice.domain.port.EventStore;
import dev.perecollet.agentoffice.domain.port.LiveUpdates;
import dev.perecollet.agentoffice.domain.port.ProjectRepository;
import dev.perecollet.agentoffice.domain.port.SessionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RecordEvent {

	private final ProjectRepository projects;

	private final SessionRepository sessions;

	private final EventStore events;

	private final LiveUpdates liveUpdates;

	public RecordEvent(ProjectRepository projects, SessionRepository sessions, EventStore events,
			LiveUpdates liveUpdates) {
		this.projects = projects;
		this.sessions = sessions;
		this.events = events;
		this.liveUpdates = liveUpdates;
	}

	@Transactional
	public void execute(OwnerId owner, HookEvent event) {
		Session session = sessions.findForUpdate(owner, event.sessionId()).orElseGet(() -> createSession(owner, event));
		if (!events.save(owner, event)) {
			return;
		}
		Session updated = session.apply(event);
		if (!updated.equals(session)) {
			sessions.update(updated);
		}
		liveUpdates.publish(owner, event.sessionId());
	}

	private Session createSession(OwnerId owner, HookEvent event) {
		Project project = projects.find(owner, event.project()).orElseGet(() -> {
			Project created = new Project(owner, event.project());
			projects.create(created);
			return created;
		});
		return sessions.create(Session.startedBy(event, project));
	}

}
