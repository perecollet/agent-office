package dev.perecollet.agentoffice.infrastructure.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

import dev.perecollet.agentoffice.application.AuthenticateApiKey;
import dev.perecollet.agentoffice.application.LogIn;
import dev.perecollet.agentoffice.application.RecordEvent;
import dev.perecollet.agentoffice.domain.model.HookEvent;
import dev.perecollet.agentoffice.domain.model.OwnerId;
import dev.perecollet.agentoffice.domain.model.ToolUse;
import dev.perecollet.agentoffice.infrastructure.in.security.SecurityConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

@WebMvcTest(controllers = IngestController.class)
@Import(SecurityConfiguration.class)
@ExtendWith(OutputCaptureExtension.class)
class IngestControllerTest {

	static final String KEY = "ao_the-expected-key";

	private static final OwnerId OWNER = new OwnerId(UUID.randomUUID());

	private static final Path FIXTURES = Path.of("../hooks/fixtures");
	private static final String EVENT_ID = "0b5a1c1e-6f0e-4d55-9a53-0c8f4f3c2a11";
	private static final String SECRET = "S3cr3t";

	private final JsonMapper json = new JsonMapper();

	@Autowired
	private MockMvcTester mvc;

	@MockitoBean
	private RecordEvent recordEvent;

	@MockitoBean
	private LogIn logIn;

	@MockitoBean
	private AuthenticateApiKey authenticateApiKey;

	@BeforeEach
	void accept_the_key_of_the_owner() {
		when(authenticateApiKey.execute(KEY)).thenReturn(Optional.of(OWNER));
	}

	@ParameterizedTest
	@MethodSource("fixtures")
	void accepts_every_event_of_the_hook(String fixture) {
		ObjectNode event = event(fixture);

		assertThat(post(event)).hasStatus(HttpStatus.ACCEPTED)
			.bodyJson().isStrictlyEqualTo("{\"event_id\": \"" + EVENT_ID + "\"}");

		HookEvent recorded = recorded();
		assertThat(recorded.type()).isEqualTo(event.get("hook_event_name").asString());
		assertThat(recorded.sessionId()).isEqualTo(event.get("session_id").asString());
		assertThat(recorded.toString()).doesNotContain("removed>"); // contents, prompts and replies in the fixtures
	}

	@Test
	void maps_the_fields_of_a_tool_event() {
		ObjectNode event = event("PostToolUseFailure.json").put("agent_id", "a1").put("agent_type", "Explore")
			.put("source", "startup").put("reason", "other").put("trigger", "auto").put("notification_type", "idle");
		((ObjectNode) event.get("tool_input")).put("file_path", "/a.txt").put("subagent_type", "Plan");

		assertThat(post(event)).hasStatus(HttpStatus.ACCEPTED);

		assertThat(recorded()).isEqualTo(new HookEvent(UUID.fromString(EVENT_ID), "PostToolUseFailure",
				Instant.parse("2026-12-17T10:00:00.123Z"), "6aff2cea-3f06-429d-820b-49c4debaab01", "agent-office", "a1",
				"Explore",
				new ToolUse("Bash", "toolu_01K29VYLophVCEQiAsq43bUo", "/a.txt", "cat missing-file.txt",
						"Attempt to print missing-file.txt (expected to fail)", "Plan", 9L, false),
				"startup", "claude-example-model", "other", "auto", "idle"));
	}

	@ParameterizedTest
	@ValueSource(strings = { "file_path", "notebook_path", "path" })
	void takes_the_path_from_any_of_its_fields_and_cuts_it(String field) {
		ObjectNode event = event("PreToolUse.json");
		event.putObject("tool_input").put(field, "x".repeat(201));

		assertThat(post(event)).hasStatus(HttpStatus.ACCEPTED);

		assertThat(recorded().tool().path()).isEqualTo("x".repeat(200));
	}

	@Test
	void accepts_unknown_fields_and_event_types_without_logging_them(CapturedOutput output) {
		ObjectNode event = event("UserPromptSubmit.json").put("hook_event_name", "BrandNewEvent").put("prompt", SECRET);
		event.putObject("new_field").put("nested", SECRET);

		assertThat(post(event)).hasStatus(HttpStatus.ACCEPTED);

		assertThat(recorded().type()).isEqualTo("BrandNewEvent");
		assertThat(recorded().toString()).doesNotContain(SECRET);
		assertThat(output).doesNotContain(SECRET).doesNotContain(KEY);
	}

	@ParameterizedTest
	@ValueSource(strings = { "event_id", "hook_event_name", "session_id", "project", "occurred_at" })
	void rejects_a_missing_or_blank_required_field(String field, CapturedOutput output) {
		ObjectNode event = event("UserPromptSubmit.json").put("prompt", SECRET);

		assertRejected(event.put(field, " ").toString(), output);
		assertRejected(event.put(field, "\0").toString(), output);
		event.remove(field);
		assertRejected(event.toString(), output);
	}

	@ParameterizedTest
	@ValueSource(strings = { SECRET, "1765965600123", "2026-12-17T10:00:00Z", "2026-12-17T10:00:00.123456Z",
			"2026-12-17T10:00:00.123", "2026-12-17T10:00:00.123+01:00", "2026-02-30T10:00:00.123Z" })
	void rejects_an_invalid_time(String occurredAt, CapturedOutput output) {
		assertRejected(event("Stop.json").put("occurred_at", occurredAt).toString(), output);
	}

	@ParameterizedTest
	@ValueSource(strings = { "", "null", SECRET, "{\"prompt\": \"" + SECRET, "[\"" + SECRET + "\"]",
			"{\"event_id\": \"" + SECRET + "\"}", "{\"duration_ms\": \"" + SECRET + "\"}" })
	void rejects_a_malformed_body(String body, CapturedOutput output) {
		assertRejected(body, output);
	}

	@Test
	void rejects_a_request_without_the_right_key(CapturedOutput output) {
		String body = event("Stop.json").put("prompt", SECRET).toString();

		assertThat(mvc.post().uri("/api/ingest").contentType(MediaType.APPLICATION_JSON).content(body))
			.hasStatus(HttpStatus.UNAUTHORIZED);
		for (String wrong : List.of("", SECRET, KEY + "x", KEY.toUpperCase())) {
			assertThat(post(body, wrong)).hasStatus(HttpStatus.UNAUTHORIZED).body().isEmpty();
		}

		verifyNoInteractions(recordEvent);
		assertThat(output).doesNotContain(SECRET).doesNotContain(KEY);
	}

	@Test
	void accepts_a_body_of_exactly_the_limit_and_rejects_one_byte_more(CapturedOutput output) {
		assertThat(post(paddedTo(65536, "Stop.json"), KEY)).hasStatus(HttpStatus.ACCEPTED);
		verify(recordEvent).execute(eq(OWNER), any(HookEvent.class));
		clearInvocations(recordEvent);

		assertThat(post(paddedTo(65537, "Stop.json"), KEY)).hasStatus(HttpStatus.PAYLOAD_TOO_LARGE).body().isEmpty();

		verifyNoInteractions(recordEvent);
		assertThat(output).doesNotContain(SECRET);
	}

	@Test
	void checks_the_key_before_the_size_of_the_body(CapturedOutput output) {
		String body = paddedTo(65537, "Stop.json");

		assertThat(mvc.post().uri("/api/ingest").contentType(MediaType.APPLICATION_JSON).content(body))
			.hasStatus(HttpStatus.UNAUTHORIZED).body().isEmpty();
		assertThat(post(body, "wrong-key")).hasStatus(HttpStatus.UNAUTHORIZED).body().isEmpty();

		verifyNoInteractions(recordEvent);
		assertThat(output).doesNotContain(SECRET);
	}

	static Stream<String> fixtures() throws IOException {
		try (Stream<Path> files = Files.list(FIXTURES)) {
			return files.map(file -> file.getFileName().toString()).sorted().toList().stream();
		}
	}

	/** The fixtures are the input of the hook, which adds these three fields before sending the event. */
	private ObjectNode event(String fixture) {
		return ((ObjectNode) json.readTree(FIXTURES.resolve(fixture)))
			.put("event_id", EVENT_ID)
			.put("occurred_at", "2026-12-17T10:00:00.123Z")
			.put("project", "agent-office");
	}

	/** A valid event with an ignored field that pads the serialized body to exactly this many bytes. */
	private String paddedTo(int bytes, String fixture) {
		ObjectNode event = event(fixture).put("prompt", SECRET).put("padding", "");
		int missing = bytes - event.toString().getBytes(StandardCharsets.UTF_8).length;
		String body = event.put("padding", "x".repeat(missing)).toString();
		assertThat(body.getBytes(StandardCharsets.UTF_8)).hasSize(bytes);
		return body;
	}

	private MvcTestResult post(ObjectNode event) {
		return post(event.toString(), KEY);
	}

	private MvcTestResult post(String body, String key) {
		return mvc.post().uri("/api/ingest").header("X-API-Key", key).contentType(MediaType.APPLICATION_JSON)
			.content(body).exchange();
	}

	private void assertRejected(String body, CapturedOutput output) {
		assertThat(post(body, KEY)).hasStatus(HttpStatus.BAD_REQUEST)
			.bodyJson().isStrictlyEqualTo("{\"error\": \"The body is not a valid event\"}");
		verifyNoInteractions(recordEvent);
		assertThat(output).doesNotContain(SECRET).doesNotContain(KEY);
	}

	private HookEvent recorded() {
		ArgumentCaptor<HookEvent> event = ArgumentCaptor.forClass(HookEvent.class);
		verify(recordEvent).execute(eq(OWNER), event.capture());
		return event.getValue();
	}

}
