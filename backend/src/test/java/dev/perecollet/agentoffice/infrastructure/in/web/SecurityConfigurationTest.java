package dev.perecollet.agentoffice.infrastructure.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oauth2Login;

import dev.perecollet.agentoffice.application.GetAppVersion;
import dev.perecollet.agentoffice.application.GetOfficeSnapshot;
import dev.perecollet.agentoffice.application.ListSessions;
import dev.perecollet.agentoffice.application.LogIn;
import dev.perecollet.agentoffice.application.RecordEvent;
import dev.perecollet.agentoffice.application.StreamOffice;
import dev.perecollet.agentoffice.domain.model.AppVersion;
import dev.perecollet.agentoffice.domain.model.OwnerId;
import dev.perecollet.agentoffice.infrastructure.in.security.LoggedInUser;
import dev.perecollet.agentoffice.infrastructure.in.security.SecurityConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.OAuth2LoginRequestPostProcessor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@WebMvcTest(controllers = { IngestController.class, MeController.class, SessionController.class,
		VersionController.class }, properties = "agent-office.ingest.api-key=" + SecurityConfigurationTest.KEY)
@Import(SecurityConfiguration.class)
class SecurityConfigurationTest {

	static final String KEY = "the-expected-key";

	private static final String EVENT = """
			{"event_id": "0b5a1c1e-6f0e-4d55-9a53-0c8f4f3c2a11", "hook_event_name": "Stop",
			 "occurred_at": "2026-12-17T10:00:00.123Z", "project": "project", "session_id": "session"}""";

	@Autowired
	private MockMvcTester mvc;

	@MockitoBean
	private LogIn logIn;

	@MockitoBean
	private RecordEvent recordEvent;

	@MockitoBean
	private ListSessions listSessions;

	@MockitoBean
	private GetOfficeSnapshot getOfficeSnapshot;

	@MockitoBean
	private StreamOffice streamOffice;

	@MockitoBean
	private GetAppVersion getAppVersion;

	@Test
	void serves_the_page_and_the_version_without_a_login() {
		when(getAppVersion.execute()).thenReturn(new AppVersion("1.2.3"));

		assertThat(mvc.get().uri("/api/version")).hasStatusOk();
		// There is no page in this test: a 404 means that the request got past the security.
		for (String path : new String[] { "/", "/index.html", "/favicon.svg", "/assets/index.js" }) {
			assertThat(mvc.get().uri(path)).as(path).hasStatus(HttpStatus.NOT_FOUND);
		}
	}

	@ParameterizedTest
	@ValueSource(strings = { "/api/me", "/api/sessions", "/api/sessions/session/events",
			"/api/sessions/session/stream", "/api/nothing", "/nothing", "/login", "/actuator/health" })
	void answers_401_and_never_redirects_a_request_without_a_login(String path) {
		assertThat(mvc.get().uri(path).accept(MediaType.TEXT_HTML)).hasStatus(HttpStatus.UNAUTHORIZED)
			.headers().doesNotContainHeader("Location");
	}

	@Test
	void lets_a_login_through_and_keeps_the_404_of_what_does_not_exist() {
		assertThat(mvc.get().uri("/api/sessions").with(user())).hasStatusOk();
		assertThat(mvc.get().uri("/api/nothing").with(user())).hasStatus(HttpStatus.NOT_FOUND);
	}

	@Test
	void takes_events_with_only_the_key_and_sets_no_cookie() {
		assertThat(mvc.post().uri("/api/ingest").header("X-API-Key", KEY).contentType(MediaType.APPLICATION_JSON)
			.content(EVENT)).hasStatus(HttpStatus.ACCEPTED).headers().doesNotContainHeader("Set-Cookie");
	}

	@Test
	void does_not_let_a_login_post_events_without_the_key() {
		assertThat(mvc.post().uri("/api/ingest").with(user()).contentType(MediaType.APPLICATION_JSON).content(EVENT))
			.hasStatus(HttpStatus.UNAUTHORIZED);
	}

	@Test
	void does_not_let_the_key_read_anything() {
		for (String path : new String[] { "/api/me", "/api/sessions", "/api/sessions/session/events" }) {
			assertThat(mvc.get().uri(path).header("X-API-Key", KEY)).as(path).hasStatus(HttpStatus.UNAUTHORIZED);
		}
	}

	@Test
	void checks_the_csrf_token_of_a_post_before_the_login() {
		assertThat(mvc.post().uri("/api/sessions")).hasStatus(HttpStatus.FORBIDDEN);
		assertThat(mvc.post().uri("/api/sessions").with(csrf())).hasStatus(HttpStatus.UNAUTHORIZED);
	}

	@Test
	void logs_out_with_204_and_without_a_csrf_token() {
		assertThat(mvc.post().uri("/logout").with(user())).hasStatus(HttpStatus.NO_CONTENT);
	}

	private static OAuth2LoginRequestPostProcessor user() {
		return oauth2Login().oauth2User(new LoggedInUser(OwnerId.SINGLE, "alice"));
	}

}
