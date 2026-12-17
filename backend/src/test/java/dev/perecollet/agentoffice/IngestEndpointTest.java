package dev.perecollet.agentoffice;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@IntegrationTest
class IngestEndpointTest {

	@Autowired
	private MockMvcTester mvc;

	@Test
	void accepts_an_event_through_all_layers() {
		assertThat(mvc.post().uri("/api/ingest")
			.header("X-API-Key", IntegrationTest.API_KEY)
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
					{
					  "event_id": "0b5a1c1e-6f0e-4d55-9a53-0c8f4f3c2a11",
					  "occurred_at": "2026-12-17T10:00:00.123Z",
					  "project": "agent-office",
					  "session_id": "session",
					  "hook_event_name": "Stop"
					}
					"""))
			.hasStatus(HttpStatus.ACCEPTED);
	}

	@Test
	void rejects_a_request_without_the_key() {
		assertThat(mvc.post().uri("/api/ingest").contentType(MediaType.APPLICATION_JSON).content("{}"))
			.hasStatus(HttpStatus.UNAUTHORIZED);
	}

}
