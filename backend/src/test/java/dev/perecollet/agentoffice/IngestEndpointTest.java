package dev.perecollet.agentoffice;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import dev.perecollet.agentoffice.domain.model.OwnerId;
import dev.perecollet.agentoffice.domain.model.StoredEvent;
import dev.perecollet.agentoffice.domain.port.EventStore;
import dev.perecollet.agentoffice.domain.port.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

@IntegrationTest
class IngestEndpointTest {

	@LocalServerPort
	private int port;

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private EventStore events;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private UserRepository users;

	private OwnerId owner;

	private String apiKey;

	@BeforeEach
	void log_in_and_create_a_key() throws Exception {
		long githubId = ThreadLocalRandom.current().nextLong(1_000_000_000_000L, Long.MAX_VALUE);
		TestBrowser browser = new TestBrowser(port);
		assertThat(browser.login(githubId + ".alice").statusCode()).isEqualTo(302);
		owner = users.findByGithubId(githubId).orElseThrow().id();
		apiKey = browser.createApiKey();
	}

	@Test
	void stores_a_posted_event_without_the_content_it_must_not_keep() {
		UUID id = UUID.randomUUID();
		JsonMapper json = new JsonMapper();
		ObjectNode body = ((ObjectNode) json.readTree(Path.of("../hooks/fixtures/PostToolUse.json")))
			.put("event_id", id.toString())
			.put("occurred_at", "2026-12-17T10:00:00.123Z")
			.put("project", "agent-office")
			.put("prompt", "S3cr3t");
		((ObjectNode) body.get("tool_input")).put("content", "S3cr3t");

		assertThat(mvc.post().uri("/api/ingest")
			.header("X-API-Key", apiKey)
			.contentType(MediaType.APPLICATION_JSON)
			.content(body.toString()))
			.hasStatus(HttpStatus.ACCEPTED);

		assertThat(events.findBySession(owner, body.get("session_id").asString()))
			.extracting(StoredEvent::event)
			.filteredOn(event -> event.id().equals(id))
			.singleElement()
			.satisfies(event -> {
				assertThat(event.type()).isEqualTo("PostToolUse");
				assertThat(event.project()).isEqualTo("agent-office");
				assertThat(event.occurredAt()).isEqualTo("2026-12-17T10:00:00.123Z");
				assertThat(event.tool().name()).isEqualTo(body.get("tool_name").asString());
			});
		assertThat(jdbc.queryForObject("select events::text from events where event_id = ?", String.class, id))
			.doesNotContain("S3cr3t")
			.doesNotContain("removed>"); // contents in the fixture
	}

	@Test
	void limits_the_size_of_a_chunked_body() throws Exception {
		assertThat(postChunked(paddedTo(65536))).isEqualTo(202);
		assertThat(postChunked(paddedTo(65537))).isEqualTo(413);
	}

	@Test
	void rejects_a_request_without_the_key() {
		assertThat(mvc.post().uri("/api/ingest").contentType(MediaType.APPLICATION_JSON).content("{}"))
			.hasStatus(HttpStatus.UNAUTHORIZED);
	}

	/** A valid event with an ignored field that pads the serialized body to exactly this many bytes. */
	private String paddedTo(int bytes) {
		ObjectNode event = ((ObjectNode) new JsonMapper().readTree(Path.of("../hooks/fixtures/Stop.json")))
			.put("event_id", UUID.randomUUID().toString())
			.put("occurred_at", "2026-12-17T10:00:00.123Z")
			.put("project", "agent-office")
			.put("padding", "");
		int missing = bytes - event.toString().getBytes(StandardCharsets.UTF_8).length;
		String body = event.put("padding", "x".repeat(missing)).toString();
		assertThat(body.getBytes(StandardCharsets.UTF_8)).hasSize(bytes);
		return body;
	}

	/** Sends the body with HTTP/1.1 chunked encoding (no Content-Length) and returns the status. */
	private int postChunked(String body) throws Exception {
		HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/ingest"))
			.version(HttpClient.Version.HTTP_1_1)
			.header("X-API-Key", apiKey)
			.header("Content-Type", "application/json")
			.POST(HttpRequest.BodyPublishers.ofInputStream(() -> new ByteArrayInputStream(body.getBytes(StandardCharsets.UTF_8))))
			.build();
		return HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build()
			.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
	}

}
