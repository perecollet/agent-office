package dev.perecollet.agentoffice;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;

/**
 * Stands in for the token and user endpoints of GitHub. The authorization code says who logs in, as
 * {@code <github id>.<login>}, and the other codes fail in one way each: {@code error}, {@code html}, {@code nouser}
 * and {@code noid}. The user endpoint also returns an email and the token is a recognisable secret, so that the
 * tests can check that neither is kept.
 */
@TestConfiguration(proxyBeanMethods = false)
class FakeGithub {

	static final String TOKEN_PREFIX = "secret-token-";

	static final String EMAIL = "private@example.test";

	static final String BODY_OF_AN_ERROR = "secret-body-of-an-error";

	@Bean
	static Server fakeGithubServer() throws IOException {
		HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
		server.createContext("/token", FakeGithub::token);
		server.createContext("/user", FakeGithub::user);
		server.start();
		return new Server(server);
	}

	@Bean
	static DynamicPropertyRegistrar githubUrls(Server server) {
		String url = "http://localhost:" + server.http().getAddress().getPort();
		String provider = "spring.security.oauth2.client.provider.githubpublic.";
		return registry -> {
			registry.add(provider + "token-uri", () -> url + "/token");
			registry.add(provider + "user-info-uri", () -> url + "/user");
		};
	}

	/** Closed by Spring when the context closes. */
	record Server(HttpServer http) implements AutoCloseable {

		@Override
		public void close() {
			http.stop(0);
		}

	}

	private static void token(HttpExchange exchange) throws IOException {
		String form = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
		String code = form.replaceAll(".*(?:^|&)code=([^&]*).*", "$1");
		switch (code) {
			case "html" -> answer(exchange, 502, "text/html", "<html>" + BODY_OF_AN_ERROR + "</html>");
			case "error" -> answer(exchange, 200, "application/json",
					"{\"error\":\"bad_verification_code\",\"error_description\":\"" + BODY_OF_AN_ERROR + "\"}");
			default -> answer(exchange, 200, "application/json",
					"{\"access_token\":\"" + TOKEN_PREFIX + code + "\",\"token_type\":\"bearer\"}");
		}
	}

	private static void user(HttpExchange exchange) throws IOException {
		String bearer = exchange.getRequestHeaders().getFirst("Authorization");
		String code = bearer.substring("Bearer ".length() + TOKEN_PREFIX.length());
		if (code.equals("nouser")) {
			answer(exchange, 500, "application/json", "{\"message\":\"" + BODY_OF_AN_ERROR + "\"}");
			return;
		}
		if (code.equals("noid")) {
			answer(exchange, 200, "application/json", "{\"login\":\"alice\",\"email\":\"" + EMAIL + "\"}");
			return;
		}
		String[] user = code.split("\\.", 2);
		answer(exchange, 200, "application/json",
				"{\"id\":" + user[0] + ",\"login\":\"" + user[1] + "\",\"email\":\"" + EMAIL + "\"}");
	}

	private static void answer(HttpExchange exchange, int status, String type, String body) throws IOException {
		byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
		exchange.getResponseHeaders().set("Content-Type", type);
		exchange.sendResponseHeaders(status, bytes.length);
		exchange.getResponseBody().write(bytes);
		exchange.close();
	}

}
