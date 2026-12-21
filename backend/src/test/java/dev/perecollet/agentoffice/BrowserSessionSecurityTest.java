package dev.perecollet.agentoffice;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpClient;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import org.apache.catalina.Container;
import org.apache.catalina.Context;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.tomcat.TomcatWebServer;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.boot.test.web.server.LocalServerPort;

/** Real HTTP, because MockMvc does not keep cookies or a session like a browser does. */
@IntegrationTest
class BrowserSessionSecurityTest {

	private final long githubId = ThreadLocalRandom.current().nextLong(1_000_000_000_000L, Long.MAX_VALUE);

	@LocalServerPort
	private int port;

	@Autowired
	private WebServerApplicationContext server;

	private TestBrowser browser;

	@BeforeEach
	void open_a_browser() {
		browser = new TestBrowser(port);
	}

	@Test
	void sets_the_session_cookie_http_only_and_same_site_lax_without_secure_over_http() throws Exception {
		String cookie = setCookie(browser.login(githubId + ".alice"), "JSESSIONID");

		assertThat(cookie).contains("HttpOnly").containsIgnoringCase("SameSite=Lax").doesNotContain("Secure");
	}

	@Test
	void marks_the_cookies_secure_and_sends_hsts_behind_the_proxy() throws Exception {
		HttpResponse<String> response = browser.send(browser.request("/oauth2/authorization/github")
			.header("X-Forwarded-Proto", "https").header("X-Forwarded-Host", "office.perecollet.dev")
			.header("X-Forwarded-For", "192.168.1.20"));

		assertThat(setCookie(response, "JSESSIONID")).contains("Secure");
		assertThat(setCookie(response, "XSRF-TOKEN")).contains("Secure");
		assertThat(response.headers().firstValue("Strict-Transport-Security")).isPresent();
	}

	@Test
	void changes_the_session_id_when_the_user_logs_in() throws Exception {
		String before = browser.get("/oauth2/authorization/github").headers().allValues("Set-Cookie").stream()
			.filter(cookie -> cookie.startsWith("JSESSIONID=")).findFirst().orElseThrow();
		String oldId = browser.cookie("JSESSIONID").orElseThrow();

		browser.login(githubId + ".alice");

		assertThat(before).startsWith("JSESSIONID=" + oldId);
		assertThat(browser.cookie("JSESSIONID").orElseThrow()).isNotEqualTo(oldId);
		HttpResponse<String> withOldId = HttpClient.newHttpClient().send(
				browser.request("/api/me").header("Cookie", "JSESSIONID=" + oldId).build(), BodyHandlers.ofString());
		assertThat(withOldId.statusCode()).isEqualTo(401);
	}

	@Test
	void gives_the_page_a_csrf_token_after_login_and_after_logout() throws Exception {
		browser.get("/api/me");
		String beforeLogin = browser.cookie("XSRF-TOKEN").orElseThrow();

		browser.login(githubId + ".alice");
		String afterLogin = browser.cookie("XSRF-TOKEN").orElseThrow();

		assertThat(afterLogin).isNotEqualTo(beforeLogin);
		assertThat(browser.send(browser.request("/logout").POST(BodyPublishers.noBody()))
			.statusCode()).isEqualTo(403);
		assertThat(browser.get("/api/me").statusCode()).isEqualTo(200);
		assertThat(browser.post("/logout").statusCode()).isEqualTo(204);

		assertThat(browser.get("/api/me").statusCode()).isEqualTo(401);
		assertThat(browser.cookie("XSRF-TOKEN").orElseThrow()).isNotEqualTo(afterLogin);
	}

	@Test
	void expires_a_login_after_seven_days_without_use() {
		List<Container> contexts = List.of(((TomcatWebServer) server.getWebServer()).getTomcat().getHost()
			.findChildren());

		assertThat(contexts).singleElement().satisfies(context -> assertThat(((Context) context).getSessionTimeout())
			.isEqualTo(7 * 24 * 60));
	}

	@Test
	void protects_the_page_with_the_security_headers() throws Exception {
		HttpResponse<String> page = browser.get("/");

		assertThat(page.statusCode()).isEqualTo(200);
		assertThat(page.headers().firstValue("Content-Security-Policy")).hasValue(
				"default-src 'self'; base-uri 'self'; object-src 'none'; frame-ancestors 'none'");
		assertThat(page.headers().firstValue("X-Content-Type-Options")).hasValue("nosniff");
		assertThat(page.headers().firstValue("Referrer-Policy")).hasValue("same-origin");
		assertThat(page.headers().firstValue("Cache-Control")).hasValue("no-cache");
	}

	private static String setCookie(HttpResponse<?> response, String name) {
		return response.headers().allValues("Set-Cookie").stream().filter(cookie -> cookie.startsWith(name + "="))
			.findFirst().orElseThrow();
	}

}
