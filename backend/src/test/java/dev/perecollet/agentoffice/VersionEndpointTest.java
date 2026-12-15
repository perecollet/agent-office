package dev.perecollet.agentoffice;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@IntegrationTest
class VersionEndpointTest {

	@Autowired
	private MockMvcTester mvc;

	@Test
	void serves_the_version_through_all_layers() {
		assertThat(mvc.get().uri("/api/version"))
			.hasStatusOk()
			.bodyJson().extractingPath("$.version").asString().isNotBlank();
	}

}
