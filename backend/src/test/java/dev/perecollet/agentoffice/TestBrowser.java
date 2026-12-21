package dev.perecollet.agentoffice;

import java.io.IOException;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.HttpCookie;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.util.Optional;
import java.util.stream.Collectors;

import tools.jackson.databind.json.JsonMapper;

/** A client with cookies that does not follow redirects, which logs in through the fake GitHub like a browser. */
class TestBrowser {

	private final int port;

	private final CookieManager cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);

	private final HttpClient http = HttpClient.newBuilder().cookieHandler(cookies).build();

	TestBrowser(int port) {
		this.port = port;
	}

	HttpClient http() {
		return http;
	}

	HttpRequest.Builder request(String path) {
		return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
	}

	HttpResponse<String> get(String path) throws IOException, InterruptedException {
		return send(request(path));
	}

	/** Sends the CSRF token that the page would read from its cookie. */
	HttpResponse<String> post(String path) throws IOException, InterruptedException {
		HttpRequest.Builder post = request(path).POST(HttpRequest.BodyPublishers.noBody());
		cookie("XSRF-TOKEN").ifPresent(token -> post.header("X-XSRF-TOKEN", token));
		return send(post);
	}

	/** Creates an API key for the logged in user and returns it, which is the only time that the server shows it. */
	String createApiKey() throws IOException, InterruptedException {
		if (cookie("XSRF-TOKEN").isEmpty()) {
			get("/api/me"); // any request without the cookie gets one
		}
		HttpResponse<String> created = post("/api/keys");
		if (created.statusCode() != 201) {
			throw new IllegalStateException("The key was not created: " + created.statusCode());
		}
		return new JsonMapper().readTree(created.body()).get("key").asString();
	}

	/** The value of a cookie that the browser keeps for the server. */
	Optional<String> cookie(String name) {
		return cookies.getCookieStore().getCookies().stream().filter(cookie -> cookie.getName().equals(name))
			.map(HttpCookie::getValue).findFirst();
	}

	HttpResponse<String> send(HttpRequest.Builder request) throws IOException, InterruptedException {
		return http.send(request.build(), BodyHandlers.ofString());
	}

	/** Starts the login and comes back from GitHub with the code, which the fake GitHub reads as {@code <id>.<login>}. */
	HttpResponse<String> login(String code) throws IOException, InterruptedException {
		return comeBack("code=" + code);
	}

	/** Comes back from GitHub with these parameters, such as {@code error=access_denied} when the user cancels. */
	HttpResponse<String> comeBack(String parameters) throws IOException, InterruptedException {
		String state = location(get("/oauth2/authorization/github")).replaceAll(".*[?&]state=([^&]*).*", "$1");
		return get("/login/oauth2/code/github?" + parameters + "&state=" + state);
	}

	/** The path and the query of the redirect, or the whole address if it goes to another host. */
	static String location(HttpResponse<?> response) {
		String location = response.headers().firstValue("Location").orElseThrow();
		URI uri = URI.create(location);
		if (!"localhost".equals(uri.getHost())) {
			return location;
		}
		return uri.getRawPath() + (uri.getRawQuery() == null ? "" : "?" + uri.getRawQuery());
	}

	/** The Cookie header that the browser would send now. */
	String cookieHeader() {
		return cookies.getCookieStore().getCookies().stream().map(HttpCookie::toString).collect(Collectors.joining("; "));
	}

}
