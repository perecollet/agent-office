package dev.perecollet.agentoffice;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

import dev.perecollet.agentoffice.domain.model.OwnerId;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Uses a real connection, because MockMvc neither sends the headers nor closes like a browser does. */
@IntegrationTest
@ExtendWith(OutputCaptureExtension.class)
@Timeout(30)
class SessionStreamTest {

	private final JsonMapper json = new JsonMapper();

	private final String session = UUID.randomUUID().toString();

	@LocalServerPort
	private int port;

	private TestBrowser browser;

	@Autowired
	private JdbcTemplate jdbc;

	private HttpClient http;

	private String apiKey;

	/** The sessions are still read with the owner of the first login, so this user takes it. */
	@BeforeEach
	void log_in_as_the_first_user_and_create_a_key() throws Exception {
		jdbc.update("update users set github_id = null, login = null where id = ?", OwnerId.SINGLE.value());
		browser = new TestBrowser(port);
		http = browser.http();
		assertThat(browser.login(ThreadLocalRandom.current().nextLong(1_000_000_000_000L, Long.MAX_VALUE) + ".alice")
			.statusCode()).isEqualTo(302);
		apiKey = browser.createApiKey();
	}

	@AfterEach
	void disconnect() {
		http.shutdownNow();
	}

	@Test
	void follows_a_session_live_and_resumes_after_a_disconnection() throws Exception {
		String last = ingest(session, "2026-12-17T10:00:02.000Z");
		String late = ingest(session, "2026-12-17T10:00:01.000Z");

		List<JsonNode> loaded = StreamSupport.stream(get("/events").spliterator(), false).toList();
		assertThat(loaded).extracting(event -> event.get("event_id").asString()).containsExactly(late, last);
		long highest = loaded.stream().mapToLong(event -> event.get("sequence").asLong()).max().orElseThrow();
		assertThat(loaded.getFirst().get("sequence").asLong()).isEqualTo(highest);

		String between = ingest(session, "2026-12-17T10:00:03.000Z");
		String lastEventId;
		try (Connection connection = open("?after=" + highest, null)) {
			assertThat(connection.next().eventId()).isEqualTo(between);
			ingest(UUID.randomUUID().toString(), "2026-12-17T10:00:04.000Z"); // another session
			String live = ingest(session, "2026-12-17T10:00:05.000Z");
			Received received = connection.next();
			assertThat(received.eventId()).isEqualTo(live);
			lastEventId = received.id();
		}

		String missed = ingest(session, "2026-12-17T10:00:06.000Z");
		String missedAndLate = ingest(session, "2026-12-17T09:00:00.000Z");
		try (Connection connection = open("?after=" + highest, lastEventId)) {
			assertThat(connection.next().eventId()).isEqualTo(missed);
			assertThat(connection.next().eventId()).isEqualTo(missedAndLate);
			String live = ingest(session, "2026-12-17T10:00:07.000Z");
			assertThat(connection.next().eventId()).isEqualTo(live);
		}
	}

	@Test
	void closing_a_stream_after_the_logout_leaves_no_security_error(CapturedOutput output) throws Exception {
		ingest(session, "2026-12-17T10:00:00.000Z");
		try (Connection connection = open("", null)) {
			assertThat(browser.post("/logout").statusCode()).isEqualTo(204);
		}

		// The server notices that the client is gone when it writes, so it needs a few events.
		for (int i = 0; i < 3; i++) {
			ingest(session, "2026-12-17T10:00:0" + (i + 1) + ".000Z");
			Thread.sleep(200);
		}

		assertThat(output).doesNotContain("AuthorizationDeniedException").doesNotContain("AccessDeniedException");
	}

	@Test
	void lists_the_session_and_returns_404_for_an_unknown_one() throws Exception {
		ingest(session, "2026-12-17T10:00:00.000Z");

		assertThat(json.readTree(http.send(request("/api/sessions").build(), BodyHandlers.ofString()).body()))
			.extracting(found -> found.get("id").asString()).contains(session);
		for (String path : List.of("/events", "/stream")) {
			HttpRequest request = request("/api/sessions/unknown" + path).header("Accept", "text/event-stream").build();
			assertThat(http.send(request, BodyHandlers.discarding()).statusCode()).as(path).isEqualTo(404);
		}
	}

	private String ingest(String sessionId, String occurredAt) throws Exception {
		String id = UUID.randomUUID().toString();
		String body = json.createObjectNode().put("event_id", id).put("occurred_at", occurredAt)
			.put("project", "project").put("session_id", sessionId).put("hook_event_name", "Stop").toString();
		HttpRequest request = request("/api/ingest").header("X-API-Key", apiKey)
			.header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body)).build();
		assertThat(http.send(request, BodyHandlers.discarding()).statusCode()).isEqualTo(202);
		return id;
	}

	private JsonNode get(String path) throws Exception {
		return json.readTree(http.send(request("/api/sessions/" + session + path).build(), BodyHandlers.ofString()).body());
	}

	private Connection open(String query, String lastEventId) throws IOException, InterruptedException {
		HttpRequest.Builder request = request("/api/sessions/" + session + "/stream" + query)
			.header("Accept", "text/event-stream");
		if (lastEventId != null) {
			request.header("Last-Event-ID", lastEventId);
		}
		HttpResponse<Stream<String>> response = http.send(request.build(), BodyHandlers.ofLines());
		assertThat(response.statusCode()).isEqualTo(200);
		return new Connection(response.body());
	}

	private HttpRequest.Builder request(String path) {
		return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
	}

	private record Received(String id, String eventId) {

	}

	private class Connection implements AutoCloseable {

		private final BlockingQueue<String> lines = new LinkedBlockingQueue<>();

		private final Stream<String> body;

		Connection(Stream<String> body) {
			this.body = body;
			Thread.ofVirtual().start(() -> body.forEach(lines::add));
		}

		/** The next event, without the comments. */
		Received next() throws InterruptedException {
			String id = null;
			while (true) {
				String line = lines.poll(5, TimeUnit.SECONDS);
				assertThat(line).as("line of the stream").isNotNull();
				if (line.startsWith("id:")) {
					id = line.substring(3);
				}
				else if (line.startsWith("data:")) {
					JsonNode data = json.readTree(line.substring(5));
					assertThat(data.get("sequence").asString()).isEqualTo(id);
					return new Received(id, data.get("event_id").asString());
				}
			}
		}

		@Override
		public void close() {
			body.close();
		}

	}

}
