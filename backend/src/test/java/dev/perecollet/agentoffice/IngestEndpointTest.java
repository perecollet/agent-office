package dev.perecollet.agentoffice;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.UUID;

import dev.perecollet.agentoffice.domain.model.OwnerId;
import dev.perecollet.agentoffice.domain.model.StoredEvent;
import dev.perecollet.agentoffice.domain.port.EventStore;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

@IntegrationTest
class IngestEndpointTest {

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private EventStore events;

	@Autowired
	private JdbcTemplate jdbc;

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
			.header("X-API-Key", IntegrationTest.API_KEY)
			.contentType(MediaType.APPLICATION_JSON)
			.content(body.toString()))
			.hasStatus(HttpStatus.ACCEPTED);

		assertThat(events.findBySession(OwnerId.SINGLE, body.get("session_id").asString()))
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
	void rejects_a_request_without_the_key() {
		assertThat(mvc.post().uri("/api/ingest").contentType(MediaType.APPLICATION_JSON).content("{}"))
			.hasStatus(HttpStatus.UNAUTHORIZED);
	}

}
