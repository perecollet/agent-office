package dev.perecollet.agentoffice;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import dev.perecollet.agentoffice.domain.model.NewApiKey;
import dev.perecollet.agentoffice.domain.model.OwnerId;
import dev.perecollet.agentoffice.domain.model.StoredEvent;
import dev.perecollet.agentoffice.domain.model.User;
import dev.perecollet.agentoffice.domain.port.ApiKeyRepository;
import dev.perecollet.agentoffice.domain.port.EventStore;
import dev.perecollet.agentoffice.domain.port.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Create a key through the API, send an event with it, revoke it and get 401. */
@IntegrationTest
class ApiKeyEndpointTest {

	private final JsonMapper json = new JsonMapper();

	private final String session = UUID.randomUUID().toString();

	@LocalServerPort
	private int port;

	@Autowired
	private UserRepository users;

	@Autowired
	private EventStore events;

	@Autowired
	private ApiKeyRepository keys;

	@Test
	void creates_a_key_sends_an_event_with_it_and_stops_after_revoking_it() throws Exception {
		long githubId = randomGithubId();
		TestBrowser alice = new TestBrowser(port);
		assertThat(alice.login(githubId + ".alice").statusCode()).isEqualTo(302);
		alice.get("/api/me");

		HttpResponse<String> created = alice.post("/api/keys");
		assertThat(created.statusCode()).isEqualTo(201);
		String id = json.readTree(created.body()).get("id").asString();
		String key = json.readTree(created.body()).get("key").asString();
		assertThat(key).matches("^ao_[A-Za-z0-9_-]{43}$");

		String eventId = UUID.randomUUID().toString();
		assertThat(ingest(key, eventId).statusCode()).isEqualTo(202);
		OwnerId owner = users.findByGithubId(githubId).orElseThrow().id();
		assertThat(events.findBySession(owner, session)).extracting(StoredEvent::event)
			.anyMatch(event -> event.id().toString().equals(eventId));

		HttpResponse<String> listed = alice.get("/api/keys");
		assertThat(listed.statusCode()).isEqualTo(200);
		assertThat(listed.body()).doesNotContain(key);
		JsonNode all = json.readTree(listed.body());
		assertThat(all).hasSize(1);
		assertThat(all.get(0).get("id").asString()).isEqualTo(id);
		assertThat(all.get(0).get("prefix").asString()).isEqualTo(key.substring(0, 11));
		assertThat(all.get(0).get("revoked_at").isNull()).isTrue();

		assertThat(delete(alice, id).statusCode()).isEqualTo(204);
		assertThat(ingest(key, UUID.randomUUID().toString()).statusCode()).isEqualTo(401);
		assertThat(delete(alice, id).statusCode()).isEqualTo(204);
		assertThat(json.readTree(alice.get("/api/keys").body()).get(0).get("revoked_at").isNull()).isFalse();
	}

	@Test
	void a_user_cannot_revoke_or_see_the_key_of_another() throws Exception {
		TestBrowser alice = new TestBrowser(port);
		assertThat(alice.login(randomGithubId() + ".alice").statusCode()).isEqualTo(302);
		alice.get("/api/me");
		String id = json.readTree(alice.post("/api/keys").body()).get("id").asString();
		TestBrowser bob = new TestBrowser(port);
		assertThat(bob.login(randomGithubId() + ".bob").statusCode()).isEqualTo(302);
		bob.get("/api/me");

		assertThat(delete(bob, id).statusCode()).isEqualTo(404);
		assertThat(delete(bob, UUID.randomUUID().toString()).statusCode()).isEqualTo(404);
		assertThat(json.readTree(bob.get("/api/keys").body())).isEmpty();
		assertThat(json.readTree(alice.get("/api/keys").body()).get(0).get("revoked_at").isNull()).isTrue();
	}

	@Test
	void the_key_of_a_user_that_is_not_on_the_allowlist_gets_401() throws Exception {
		User mallory = users.create(new User(new OwnerId(UUID.randomUUID()), randomGithubId(), "mallory"));
		NewApiKey created = NewApiKey.generate(mallory.id(), Instant.now());
		keys.create(created.apiKey());

		assertThat(ingest(created.key(), UUID.randomUUID().toString()).statusCode())
			.isEqualTo(401);
	}

	/** Without cookies, like the hook. */
	private HttpResponse<String> ingest(String key, String eventId) throws Exception {
		String body = json.createObjectNode().put("event_id", eventId).put("occurred_at", "2026-12-17T10:00:00.000Z")
			.put("project", "project").put("session_id", session).put("hook_event_name", "Stop").toString();
		TestBrowser hook = new TestBrowser(port);
		return hook.send(hook.request("/api/ingest").header("X-API-Key", key)
			.header("Content-Type", "application/json").POST(BodyPublishers.ofString(body)));
	}

	private HttpResponse<String> delete(TestBrowser browser, String id) throws Exception {
		HttpRequest.Builder delete = browser.request("/api/keys/" + id).DELETE();
		browser.cookie("XSRF-TOKEN").ifPresent(token -> delete.header("X-XSRF-TOKEN", token));
		return browser.send(delete);
	}

	private static long randomGithubId() {
		return ThreadLocalRandom.current().nextLong(1_000_000_000_000L, Long.MAX_VALUE);
	}

}
