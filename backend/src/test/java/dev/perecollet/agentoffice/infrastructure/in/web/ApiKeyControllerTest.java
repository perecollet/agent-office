package dev.perecollet.agentoffice.infrastructure.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oauth2Login;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import dev.perecollet.agentoffice.application.ApiKeyNotFoundException;
import dev.perecollet.agentoffice.application.AuthenticateApiKey;
import dev.perecollet.agentoffice.application.CreateApiKey;
import dev.perecollet.agentoffice.application.ListApiKeys;
import dev.perecollet.agentoffice.application.LogIn;
import dev.perecollet.agentoffice.application.RevokeApiKey;
import dev.perecollet.agentoffice.domain.model.ApiKey;
import dev.perecollet.agentoffice.domain.model.ApiKeyId;
import dev.perecollet.agentoffice.domain.model.NewApiKey;
import dev.perecollet.agentoffice.domain.model.OwnerId;
import dev.perecollet.agentoffice.infrastructure.in.security.LoggedInUser;
import dev.perecollet.agentoffice.infrastructure.in.security.SecurityConfiguration;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.OAuth2LoginRequestPostProcessor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@WebMvcTest(ApiKeyController.class)
@Import(SecurityConfiguration.class)
@ExtendWith(OutputCaptureExtension.class)
class ApiKeyControllerTest {

	private static final OwnerId OWNER = new OwnerId(UUID.randomUUID());
	private static final Instant NOW = Instant.parse("2026-12-21T08:00:00Z");
	private static final ApiKeyId ID = new ApiKeyId(UUID.randomUUID());
	private static final String KEY = "ao_abcdefghijklmnopqrstuvwxyz0123456789ABCDEFG";
	private static final String HASH = "e6371e423f667ee9e0df0762ce6b83ed18e5a3008f9fb8f7d4fc71ae5a048270";

	@Autowired
	private MockMvcTester mvc;

	@MockitoBean
	private CreateApiKey createApiKey;

	@MockitoBean
	private ListApiKeys listApiKeys;

	@MockitoBean
	private RevokeApiKey revokeApiKey;

	@MockitoBean
	private AuthenticateApiKey authenticateApiKey;

	@MockitoBean
	private LogIn logIn;

	@Test
	void creates_a_key_for_the_logged_in_user_and_returns_it_in_full(CapturedOutput output) {
		when(createApiKey.execute(OWNER)).thenReturn(new NewApiKey(apiKey(null), KEY));

		assertThat(mvc.post().uri("/api/keys").with(user()).with(csrf())).hasStatus(HttpStatus.CREATED).bodyJson()
			.isStrictlyEqualTo("""
					{"id": "%s", "key": "%s", "prefix": "ao_abcdefgh", "created_at": "2026-12-21T08:00:00Z"}
					""".formatted(ID.value(), KEY));

		verify(createApiKey).execute(OWNER);
		assertThat(output).doesNotContain(KEY);
	}

	@Test
	void the_created_response_does_not_show_the_key_in_to_string() {
		CreatedApiKeyResponse response = new CreatedApiKeyResponse(ID.value().toString(), KEY, "ao_abcdefgh", NOW);

		assertThat(response.toString()).doesNotContain(KEY).doesNotContain(KEY.substring("ao_".length()));
	}

	@Test
	void lists_the_keys_in_the_order_of_the_use_case_without_the_key_or_the_hash() {
		ApiKeyId otherId = new ApiKeyId(UUID.randomUUID());
		when(listApiKeys.execute(OWNER)).thenReturn(List.of(apiKey(null),
				new ApiKey(otherId, OWNER, "ao_zyxwvuts", HASH, NOW.minusSeconds(60), NOW)));

		assertThat(mvc.get().uri("/api/keys").with(user())).hasStatusOk().bodyJson().isStrictlyEqualTo("""
				[{"id": "%s", "prefix": "ao_abcdefgh", "created_at": "2026-12-21T08:00:00Z", "revoked_at": null},
				 {"id": "%s", "prefix": "ao_zyxwvuts", "created_at": "2026-12-21T07:59:00Z",
				  "revoked_at": "2026-12-21T08:00:00Z"}]
				""".formatted(ID.value(), otherId.value()));
	}

	@Test
	void never_shows_the_hash_in_any_response() {
		when(listApiKeys.execute(OWNER)).thenReturn(List.of(apiKey(null)));
		when(createApiKey.execute(OWNER)).thenReturn(new NewApiKey(apiKey(null), KEY));

		assertThat(mvc.get().uri("/api/keys").with(user())).hasStatusOk().bodyText().doesNotContain(HASH)
			.doesNotContain("hash").doesNotContain(KEY);
		assertThat(mvc.post().uri("/api/keys").with(user()).with(csrf())).hasStatus(HttpStatus.CREATED).bodyText()
			.doesNotContain(HASH).doesNotContain("hash");
	}

	@Test
	void revokes_a_key_with_204() {
		assertThat(mvc.delete().uri("/api/keys/" + ID.value()).with(user()).with(csrf()))
			.hasStatus(HttpStatus.NO_CONTENT).body().isEmpty();

		verify(revokeApiKey).execute(OWNER, ID);
	}

	@Test
	void a_key_that_is_not_found_is_a_404_without_body() {
		doThrow(new ApiKeyNotFoundException()).when(revokeApiKey).execute(OWNER, ID);

		assertThat(mvc.delete().uri("/api/keys/" + ID.value()).with(user()).with(csrf()))
			.hasStatus(HttpStatus.NOT_FOUND).body().isEmpty();

		verify(revokeApiKey).execute(OWNER, ID);
	}

	@Test
	void an_id_that_is_not_a_uuid_is_a_404_without_body_and_never_reaches_the_log(CapturedOutput output) {
		assertThat(mvc.delete().uri("/api/keys/" + KEY).with(user()).with(csrf())).hasStatus(HttpStatus.NOT_FOUND)
			.body().isEmpty();

		verifyNoInteractions(revokeApiKey);
		assertThat(output).doesNotContain(KEY).doesNotContain(KEY.substring("ao_".length()));
	}

	@Test
	void answers_401_without_a_login() {
		assertThat(mvc.get().uri("/api/keys")).hasStatus(HttpStatus.UNAUTHORIZED);
		assertThat(mvc.post().uri("/api/keys").with(csrf())).hasStatus(HttpStatus.UNAUTHORIZED);
		assertThat(mvc.delete().uri("/api/keys/" + ID.value()).with(csrf())).hasStatus(HttpStatus.UNAUTHORIZED);

		verifyNoInteractions(createApiKey, listApiKeys, revokeApiKey);
	}

	@Test
	void answers_403_to_a_change_without_the_csrf_token() {
		assertThat(mvc.post().uri("/api/keys").with(user())).hasStatus(HttpStatus.FORBIDDEN);
		assertThat(mvc.delete().uri("/api/keys/" + ID.value()).with(user())).hasStatus(HttpStatus.FORBIDDEN);

		verifyNoInteractions(createApiKey, listApiKeys, revokeApiKey);
	}

	/** Not csrf(): it replaces the token repository of the filter, which is shared with the other tests. */
	private static RequestPostProcessor csrf() {
		return request -> {
			request.setCookies(new Cookie("XSRF-TOKEN", "abc"));
			request.addHeader("X-XSRF-TOKEN", "abc");
			return request;
		};
	}

	private static OAuth2LoginRequestPostProcessor user() {
		return oauth2Login().oauth2User(new LoggedInUser(OWNER, "alice"));
	}

	private static ApiKey apiKey(Instant revokedAt) {
		return new ApiKey(ID, OWNER, KEY.substring(0, 11), HASH, NOW, revokedAt);
	}

}
