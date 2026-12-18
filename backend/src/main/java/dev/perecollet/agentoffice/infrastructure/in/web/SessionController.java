package dev.perecollet.agentoffice.infrastructure.in.web;

import java.util.List;

import dev.perecollet.agentoffice.application.GetOfficeSnapshot;
import dev.perecollet.agentoffice.application.ListSessions;
import dev.perecollet.agentoffice.application.SessionNotFoundException;
import dev.perecollet.agentoffice.application.StreamOffice;
import dev.perecollet.agentoffice.domain.model.OwnerId;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/** Every logged in user sees the same sessions until the data is split by owner. */
@RestController
@RequestMapping("/api/sessions")
class SessionController {

	private final ListSessions listSessions;

	private final GetOfficeSnapshot getOfficeSnapshot;

	private final StreamOffice streamOffice;

	SessionController(ListSessions listSessions, GetOfficeSnapshot getOfficeSnapshot, StreamOffice streamOffice) {
		this.listSessions = listSessions;
		this.getOfficeSnapshot = getOfficeSnapshot;
		this.streamOffice = streamOffice;
	}

	@GetMapping
	List<SessionResponse> list() {
		return listSessions.execute(OwnerId.SINGLE).stream().map(SessionResponse::from).toList();
	}

	@GetMapping("/{id}/events")
	List<EventResponse> events(@PathVariable String id) {
		return getOfficeSnapshot.execute(OwnerId.SINGLE, id).stream().map(EventResponse::from).toList();
	}

	/**
	 * @param after where to start, for the first connection of a browser, which cannot set headers
	 * @param lastEventId wins over {@code after}, because a browser reconnects to the same URL
	 */
	@GetMapping("/{id}/stream")
	SseEmitter stream(@PathVariable String id, @RequestParam(defaultValue = "0") long after,
			@RequestHeader(name = "Last-Event-ID", required = false) Long lastEventId) {
		SseEventStream stream = new SseEventStream();
		streamOffice.execute(OwnerId.SINGLE, id, lastEventId != null ? lastEventId : after, stream);
		return stream.emitter();
	}

	/** Without a body, because a client of the stream does not accept JSON. */
	@ExceptionHandler(SessionNotFoundException.class)
	@ResponseStatus(HttpStatus.NOT_FOUND)
	void sessionNotFound() {
	}

}
