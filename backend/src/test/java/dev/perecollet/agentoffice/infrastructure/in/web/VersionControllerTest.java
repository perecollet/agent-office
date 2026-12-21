package dev.perecollet.agentoffice.infrastructure.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import dev.perecollet.agentoffice.application.GetAppVersion;
import dev.perecollet.agentoffice.application.AuthenticateApiKey;
import dev.perecollet.agentoffice.application.LogIn;
import dev.perecollet.agentoffice.domain.model.AppVersion;
import dev.perecollet.agentoffice.infrastructure.in.security.SecurityConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@WebMvcTest(VersionController.class)
@Import(SecurityConfiguration.class)
class VersionControllerTest {

	@Autowired
	private MockMvcTester mvc;

	@MockitoBean
	private GetAppVersion getAppVersion;

	@MockitoBean
	private LogIn logIn;

	@MockitoBean
	private AuthenticateApiKey authenticateApiKey;

	@Test
	void returns_the_version_as_json() {
		when(getAppVersion.execute()).thenReturn(new AppVersion("1.2.3"));

		assertThat(mvc.get().uri("/api/version"))
			.hasStatusOk()
			.bodyJson().isStrictlyEqualTo("""
					{"version": "1.2.3"}
					""");
	}

}
