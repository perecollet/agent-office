package dev.perecollet.agentoffice.infrastructure.in.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.AbstractResource;
import org.springframework.core.io.ByteArrayResource;

class StaticFilesConfigurationTest {

	@Test
	void the_same_content_gives_the_same_etag() {
		String etag = StaticFilesConfiguration.etagOf(file("<html>one</html>"));

		assertThat(etag).matches("\"[0-9a-f]{32}\"").isEqualTo(StaticFilesConfiguration.etagOf(file("<html>one</html>")));
	}

	@Test
	void different_content_gives_a_different_etag() {
		assertThat(StaticFilesConfiguration.etagOf(file("<html>one</html>")))
				.isNotEqualTo(StaticFilesConfiguration.etagOf(file("<html>two</html>")));
	}

	@Test
	void the_file_is_closed_after_reading_it() {
		AtomicBoolean closed = new AtomicBoolean();
		AbstractResource file = new AbstractResource() {
			@Override
			public String getDescription() {
				return "tracked file";
			}

			@Override
			public InputStream getInputStream() {
				return new ByteArrayInputStream("<html>one</html>".getBytes(StandardCharsets.UTF_8)) {
					@Override
					public void close() throws IOException {
						closed.set(true);
						super.close();
					}
				};
			}
		};

		StaticFilesConfiguration.etagOf(file);

		assertThat(closed).isTrue();
	}

	private static ByteArrayResource file(String content) {
		return new ByteArrayResource(content.getBytes(StandardCharsets.UTF_8));
	}

}
