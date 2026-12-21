package dev.perecollet.agentoffice.infrastructure.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import dev.perecollet.agentoffice.application.AuthenticateApiKey;
import dev.perecollet.agentoffice.application.GetOfficeSnapshot;
import dev.perecollet.agentoffice.application.ListSessions;
import dev.perecollet.agentoffice.application.LogIn;
import dev.perecollet.agentoffice.application.SessionNotFoundException;
import dev.perecollet.agentoffice.application.StreamOffice;
import dev.perecollet.agentoffice.domain.model.HookEvent;
import dev.perecollet.agentoffice.domain.model.OwnerId;
import dev.perecollet.agentoffice.domain.model.Project;
import dev.perecollet.agentoffice.domain.model.Session;
import dev.perecollet.agentoffice.domain.model.SessionState;
import dev.perecollet.agentoffice.domain.model.StoredEvent;
import dev.perecollet.agentoffice.domain.model.ToolUse;
import dev.perecollet.agentoffice.domain.port.EventStream;
import dev.perecollet.agentoffice.infrastructure.in.security.SecurityConfiguration;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

@WebMvcTest(SessionController.class)
@Import(SecurityConfiguration.class)
@WithMockUser
class SessionControllerTest {

	private static final Instant TIME = Instant.parse("2026-12-17T10:00:00.123Z");
	private static final StoredEvent EVENT = new StoredEvent(7, new HookEvent(
			UUID.fromString("0b5a1c1e-6f0e-4d55-9a53-0c8f4f3c2a11"), "PostToolUse", TIME, "session", "project", "a1",
			"Explore", new ToolUse("Bash", "toolu_1", "/a.txt", "ls", "List", "Plan", 9L, false), "startup", "model",
			"other", "auto", "idle"));
	private static final String EVENT_JSON = """
			{"sequence":7,"event_id":"0b5a1c1e-6f0e-4d55-9a53-0c8f4f3c2a11","type":"PostToolUse",\
			"occurred_at":"2026-12-17T10:00:00.123Z","agent_id":"a1","agent_type":"Explore",\
			"tool":{"name":"Bash","use_id":"toolu_1","path":"/a.txt","command":"ls","description":"List",\
			"subagent_type":"Plan","duration_ms":9,"interrupted":false},\
			"source":"startup","model":"model","reason":"other","trigger":"auto","notification_type":"idle"}""";

	@Autowired
	private MockMvcTester mvc;

	@MockitoBean
	private LogIn logIn;

	@MockitoBean
	private AuthenticateApiKey authenticateApiKey;

	@MockitoBean
	private ListSessions listSessions;

	@MockitoBean
	private GetOfficeSnapshot getOfficeSnapshot;

	@MockitoBean
	private StreamOffice streamOffice;

	@Test
	void lists_the_sessions_in_the_given_order() {
		Project project = new Project(OwnerId.SINGLE, "project");
		when(listSessions.execute(OwnerId.SINGLE)).thenReturn(
				List.of(new Session(project, "second", SessionState.ACTIVE, TIME.plusMillis(1), null, TIME),
						new Session(project, "first", SessionState.ENDED, TIME, TIME.plusMillis(1), TIME)));

		assertThat(mvc.get().uri("/api/sessions")).hasStatusOk().bodyJson().isStrictlyEqualTo("""
				[{"id": "second", "project": "project", "state": "ACTIVE",
				  "started_at": "2026-12-17T10:00:00.124Z", "ended_at": null},
				 {"id": "first", "project": "project", "state": "ENDED",
				  "started_at": "2026-12-17T10:00:00.123Z", "ended_at": "2026-12-17T10:00:00.124Z"}]""");
	}

	@Test
	void returns_the_events_of_a_session() {
		when(getOfficeSnapshot.execute(OwnerId.SINGLE, "session")).thenReturn(List.of(EVENT));

		assertThat(mvc.get().uri("/api/sessions/session/events")).hasStatusOk()
			.bodyJson().isStrictlyEqualTo("[" + EVENT_JSON + "]");
	}

	@Test
	void streams_each_event_with_its_sequence_number_as_the_id() throws Exception {
		MvcTestResult result = mvc.get().uri("/api/sessions/session/stream").asyncExchange();
		EventStream stream = openedAfter(0);

		stream.keepAlive();
		stream.send(EVENT);
		stream.close();

		assertThat(result).hasStatusOk().hasContentTypeCompatibleWith(MediaType.TEXT_EVENT_STREAM);
		assertThat(result.getResponse().getContentAsString())
			.isEqualTo(":keep-alive\n\nid:7\ndata: " + EVENT_JSON + "\n\n");
	}

	@Test
	void starts_the_stream_after_the_given_event() {
		mvc.get().uri("/api/sessions/session/stream?after=5").asyncExchange();

		openedAfter(5);
	}

	@Test
	void last_event_id_wins_because_a_browser_reconnects_to_the_same_url() {
		mvc.get().uri("/api/sessions/session/stream?after=5").header("Last-Event-ID", "7").asyncExchange();

		openedAfter(7);
	}

	@Test
	void rejects_a_position_that_is_not_a_number() {
		assertThat(mvc.get().uri("/api/sessions/session/stream").header("Last-Event-ID", "x"))
			.hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(mvc.get().uri("/api/sessions/session/stream?after=x")).hasStatus(HttpStatus.BAD_REQUEST);

		verifyNoInteractions(streamOffice);
	}

	@Test
	void returns_404_for_an_unknown_session() {
		when(getOfficeSnapshot.execute(OwnerId.SINGLE, "unknown")).thenThrow(new SessionNotFoundException());
		doThrow(new SessionNotFoundException()).when(streamOffice)
			.execute(eq(OwnerId.SINGLE), eq("unknown"), anyLong(), any());

		assertThat(mvc.get().uri("/api/sessions/unknown/events")).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(mvc.get().uri("/api/sessions/unknown/stream").accept(MediaType.TEXT_EVENT_STREAM))
			.hasStatus(HttpStatus.NOT_FOUND);
		verify(getOfficeSnapshot).execute(OwnerId.SINGLE, "unknown");
		verify(streamOffice).execute(eq(OwnerId.SINGLE), eq("unknown"), anyLong(), any());
	}

	private EventStream openedAfter(long sequence) {
		ArgumentCaptor<EventStream> stream = ArgumentCaptor.forClass(EventStream.class);
		verify(streamOffice).execute(eq(OwnerId.SINGLE), eq("session"), eq(sequence), stream.capture());
		return stream.getValue();
	}

}
