package dev.perecollet.agentoffice;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.util.concurrent.ThreadLocalRandom;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;

/** Uses a real connection, because MockMvc does not keep a session like a browser does. */
@IntegrationTest
@ExtendWith(OutputCaptureExtension.class)
class GithubLoginTest {

	private final long githubId = ThreadLocalRandom.current().nextLong(1_000_000_000_000L, Long.MAX_VALUE);

	@LocalServerPort
	private int port;

	@Autowired
	private JdbcTemplate jdbc;

	private TestBrowser browser;

	@BeforeEach
	void open_a_browser() {
		browser = new TestBrowser(port);
	}

	@Test
	void logs_an_allowed_user_in_and_out() throws Exception {
		assertThat(browser.get("/api/me").statusCode()).isEqualTo(401);

		HttpResponse<String> login = browser.login(githubId + ".alice");

		assertThat(login.statusCode()).isEqualTo(302);
		assertThat(TestBrowser.location(login)).isEqualTo("/");
		assertThat(browser.get("/api/me").body()).isEqualTo("{\"login\":\"alice\"}");
		assertThat(jdbc.queryForObject("select login from users where github_id = ?", String.class, githubId))
			.isEqualTo("alice");

		String oldCookie = browser.cookieHeader();
		assertThat(browser.post("/logout").statusCode()).isEqualTo(204);

		assertThat(browser.get("/api/me").statusCode()).isEqualTo(401);
		HttpResponse<String> withOldCookie = HttpClient.newHttpClient()
			.send(browser.request("/api/me").header("Cookie", oldCookie).build(), HttpResponse.BodyHandlers.ofString());
		assertThat(withOldCookie.statusCode()).isEqualTo(401);
	}

	@Test
	void keeps_the_user_when_the_login_changes_on_github() throws Exception {
		browser.login(githubId + ".alice");
		String owner = jdbc.queryForObject("select id::text from users where github_id = ?", String.class, githubId);

		browser = new TestBrowser(port);
		browser.login(githubId + ".bob");

		assertThat(browser.get("/api/me").body()).isEqualTo("{\"login\":\"bob\"}");
		assertThat(jdbc.queryForList("select id::text from users where github_id = ?", String.class, githubId))
			.containsExactly(owner);
		assertThat(jdbc.queryForObject("select login from users where github_id = ?", String.class, githubId))
			.isEqualTo("bob");
	}

	@Test
	void sends_a_user_that_is_not_allowed_to_denied_without_a_session_or_a_row() throws Exception {
		HttpResponse<String> login = browser.login(githubId + ".mallory");

		assertThat(TestBrowser.location(login)).isEqualTo("/?login=denied");
		assertThat(browser.get("/api/me").statusCode()).isEqualTo(401);
		assertThat(browser.get("/api/sessions").statusCode()).isEqualTo(401);
		assertThat(jdbc.queryForObject("select count(*) from users where github_id = ?", Long.class, githubId))
			.isZero();
	}

	@ParameterizedTest
	@ValueSource(strings = { "cancel", "error", "html", "nouser", "noid" })
	void sends_any_other_failure_to_failed_without_the_body_of_the_error_in_the_log(String failure, CapturedOutput output)
			throws Exception {
		HttpResponse<String> login = failure.equals("cancel") ? browser.comeBack("error=access_denied")
				: browser.login(failure);

		assertThat(TestBrowser.location(login)).isEqualTo("/?login=failed");
		assertThat(browser.get("/api/me").statusCode()).isEqualTo(401);
		assertThat(output).doesNotContain(FakeGithub.BODY_OF_AN_ERROR).doesNotContain(FakeGithub.TOKEN_PREFIX)
			.doesNotContain(FakeGithub.EMAIL);
	}

	@Test
	void keeps_the_token_and_the_email_out_of_the_database_and_the_log(CapturedOutput output) throws Exception {
		browser.login(githubId + ".alice");

		assertThat(jdbc.queryForObject("select users::text from users where github_id = ?", String.class, githubId))
			.doesNotContain(FakeGithub.TOKEN_PREFIX).doesNotContain(FakeGithub.EMAIL);
		assertThat(output).doesNotContain(FakeGithub.TOKEN_PREFIX).doesNotContain(FakeGithub.EMAIL);
	}

	@Test
	void asks_github_only_for_the_public_profile() throws Exception {
		String authorization = browser.get("/oauth2/authorization/github").headers().firstValue("Location").orElseThrow();

		assertThat(authorization).startsWith("https://github.com/login/oauth/authorize?")
			.contains("response_type=code").doesNotContain("scope");
	}

	@Test
	void builds_the_callback_url_from_the_headers_of_the_proxy() throws Exception {
		HttpResponse<String> response = browser.send(browser.request("/oauth2/authorization/github")
			.header("X-Forwarded-Proto", "https").header("X-Forwarded-Host", "office.perecollet.dev")
			.header("X-Forwarded-For", "192.168.1.20"));

		assertThat(TestBrowser.location(response))
			.contains("redirect_uri=https://office.perecollet.dev/login/oauth2/code/github&");
	}

	@Test
	void protects_the_health_endpoints_except_the_liveness_probe() throws Exception {
		assertThat(browser.get("/actuator/health/liveness").statusCode()).isEqualTo(200);
		assertThat(browser.get("/actuator/health").statusCode()).isEqualTo(401);
	}

	@Test
	void keeps_the_404_of_a_path_that_does_not_exist_for_a_user_with_a_login() throws Exception {
		browser.login(githubId + ".alice");

		assertThat(browser.get("/api/nothing").statusCode()).isEqualTo(404);
	}

}
