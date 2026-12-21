package dev.perecollet.agentoffice.infrastructure.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oauth2Login;

import dev.perecollet.agentoffice.application.AuthenticateApiKey;
import dev.perecollet.agentoffice.application.LogIn;
import dev.perecollet.agentoffice.domain.model.OwnerId;
import dev.perecollet.agentoffice.infrastructure.in.security.LoggedInUser;
import dev.perecollet.agentoffice.infrastructure.in.security.SecurityConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@WebMvcTest(MeController.class)
@Import(SecurityConfiguration.class)
class MeControllerTest {

	@Autowired
	private MockMvcTester mvc;

	@MockitoBean
	private LogIn logIn;

	@MockitoBean
	private AuthenticateApiKey authenticateApiKey;

	@Test
	void returns_the_github_login_of_the_current_user() {
		assertThat(mvc.get().uri("/api/me").with(oauth2Login().oauth2User(new LoggedInUser(OwnerId.SINGLE, "alice"))))
			.hasStatusOk().bodyJson().isStrictlyEqualTo("""
					{"login": "alice"}
					""");
	}

	@Test
	void returns_401_without_a_login() {
		assertThat(mvc.get().uri("/api/me")).hasStatus(HttpStatus.UNAUTHORIZED);
	}

}
