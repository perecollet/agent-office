package dev.perecollet.agentoffice.infrastructure.in.web;

import java.io.IOException;
import java.io.UncheckedIOException;

import dev.perecollet.agentoffice.domain.model.StoredEvent;
import dev.perecollet.agentoffice.domain.port.EventStream;
import org.springframework.http.MediaType;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter.SseEventBuilder;

class SseEventStream implements EventStream {

	private static final long NO_TIMEOUT = 0;

	private final SseEmitter emitter = new SseEmitter(NO_TIMEOUT);

	SseEmitter emitter() {
		return emitter;
	}

	@Override
	public void send(StoredEvent event) {
		send(SseEmitter.event()
			.id(Long.toString(event.sequence()))
			.data(EventResponse.from(event), MediaType.APPLICATION_JSON));
	}

	@Override
	public void keepAlive() {
		send(SseEmitter.event().comment("keep-alive"));
	}

	@Override
	public void close() {
		emitter.complete();
	}

	private void send(SseEventBuilder event) {
		try {
			emitter.send(event);
		}
		catch (IOException ex) {
			throw new UncheckedIOException(ex);
		}
	}

}
