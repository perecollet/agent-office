package dev.perecollet.agentoffice;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.file.Files;
import java.nio.file.attribute.FileTime;
import java.time.Instant;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.io.ClassPathResource;

/**
 * Uses a real connection, because MockMvc does not follow the forward from / to index.html. The page is dated like
 * the files of the jar, to prove that the date no longer decides what the browser keeps.
 */
@IntegrationTest
class StaticFilesTest {

	private static final String JAR_DATE = "Fri, 01 Feb 1980 00:00:00 GMT";

	private final HttpClient http = HttpClient.newHttpClient();

	@LocalServerPort
	private int port;

	@BeforeEach
	void date_the_page_like_the_jar() throws IOException {
		Files.setLastModifiedTime(new ClassPathResource("test-static/index.html").getFile().toPath(),
				FileTime.from(Instant.parse("1980-02-01T00:00:00Z")));
	}

	@AfterEach
	void disconnect() {
		http.shutdownNow();
	}

	@Test
	void the_page_is_revalidated_with_an_etag_and_not_with_a_date() throws Exception {
		for (String path : new String[] { "/", "/index.html" }) {
			HttpResponse<String> response = get(path);

			assertThat(response.statusCode()).as(path).isEqualTo(200);
			assertThat(response.headers().firstValue("Cache-Control")).as(path).hasValue("no-cache");
			assertThat(response.headers().firstValue("ETag")).as(path).isPresent();
			assertThat(response.headers().firstValue("Last-Modified")).as(path).isEmpty();
		}
	}

	@Test
	void the_date_of_the_jar_does_not_make_the_browser_keep_an_old_page() throws Exception {
		for (String path : new String[] { "/", "/index.html" }) {
			HttpResponse<String> response = get(path, "If-Modified-Since", JAR_DATE);

			assertThat(response.statusCode()).as(path).isEqualTo(200);
			assertThat(response.body()).as(path).contains("test page");
		}
	}

	@Test
	void an_unchanged_page_answers_304_and_a_changed_one_answers_200() throws Exception {
		String etag = get("/").headers().firstValue("ETag").orElseThrow();

		assertThat(get("/", "If-None-Match", etag).statusCode()).isEqualTo(304);
		HttpResponse<String> changed = get("/", "If-None-Match", "\"another\"", "If-Modified-Since", JAR_DATE);
		assertThat(changed.statusCode()).isEqualTo(200);
		assertThat(changed.body()).contains("test page");
	}

	@Test
	void an_asset_is_cached_for_a_year_because_its_name_has_a_hash() throws Exception {
		HttpResponse<String> response = get("/assets/app-abc123.js");

		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(response.headers().firstValue("Cache-Control")).hasValue("max-age=31536000, public, immutable");
	}

	@Test
	void a_missing_asset_answers_404_and_is_not_cached() throws Exception {
		HttpResponse<String> response = get("/assets/missing-abc123.js");

		assertThat(response.statusCode()).isEqualTo(404);
		assertThat(response.headers().firstValue("Cache-Control")).hasValueSatisfying(
				value -> assertThat(value).contains("no-store"));
		assertThat(response.headers().firstValue("Last-Modified")).isEmpty();
	}

	private HttpResponse<String> get(String path, String... headers) throws Exception {
		HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
		if (headers.length > 0) {
			request.headers(headers);
		}
		return http.send(request.build(), BodyHandlers.ofString());
	}

}
