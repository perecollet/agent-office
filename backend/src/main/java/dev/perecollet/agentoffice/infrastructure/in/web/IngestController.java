package dev.perecollet.agentoffice.infrastructure.in.web;

import java.time.format.DateTimeParseException;

import dev.perecollet.agentoffice.application.RecordEvent;
import dev.perecollet.agentoffice.domain.model.HookEvent;
import dev.perecollet.agentoffice.domain.model.OwnerId;
import dev.perecollet.agentoffice.infrastructure.in.security.ApiKeyFilter;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/ingest")
class IngestController {

	private final RecordEvent recordEvent;

	IngestController(RecordEvent recordEvent) {
		this.recordEvent = recordEvent;
	}

	@PostMapping
	@ResponseStatus(HttpStatus.ACCEPTED)
	IngestResponse post(@RequestAttribute(ApiKeyFilter.OWNER) OwnerId owner, @Valid @RequestBody IngestRequest request) {
		HookEvent event = request.toEvent();
		recordEvent.execute(owner, event);
		return IngestResponse.from(event);
	}

	/** Without this handler Spring logs the exception, whose message contains the rejected values. */
	@ExceptionHandler({ HttpMessageNotReadableException.class, MethodArgumentNotValidException.class,
			DateTimeParseException.class, IllegalArgumentException.class })
	@ResponseStatus(HttpStatus.BAD_REQUEST)
	ErrorResponse invalidEvent() {
		return new ErrorResponse("The body is not a valid event");
	}

}
