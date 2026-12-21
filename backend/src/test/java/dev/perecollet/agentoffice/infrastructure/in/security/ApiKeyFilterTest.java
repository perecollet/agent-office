package dev.perecollet.agentoffice.infrastructure.in.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.UUID;

import dev.perecollet.agentoffice.application.AuthenticateApiKey;
import dev.perecollet.agentoffice.domain.model.OwnerId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

@ExtendWith({ MockitoExtension.class, OutputCaptureExtension.class })
class ApiKeyFilterTest {

	private static final String KEY = "ao_abcdefghijklmnopqrstuvwxyz0123456789ABCDEFG";
	private static final OwnerId OWNER = new OwnerId(UUID.randomUUID());

	@Mock
	private AuthenticateApiKey authenticate;

	private ApiKeyFilter filter;

	@BeforeEach
	void create_the_filter() {
		filter = new ApiKeyFilter(authenticate);
	}

	@Test
	void rejects_a_missing_an_empty_and_an_unknown_key_with_the_same_response(CapturedOutput output) throws Exception {
		MockHttpServletResponse missing = run(request(null), new MockFilterChain());
		MockHttpServletResponse empty = run(request(""), new MockFilterChain());
		MockHttpServletResponse unknown = run(request(KEY), new MockFilterChain());

		for (MockHttpServletResponse response : new MockHttpServletResponse[] { missing, empty, unknown }) {
			assertThat(response.getStatus()).isEqualTo(401);
			assertThat(response.getContentAsByteArray()).isEmpty();
			assertThat(response.getHeaderNames()).containsExactlyInAnyOrderElementsOf(missing.getHeaderNames());
		}
		verify(authenticate).execute(null);
		verify(authenticate).execute("");
		verify(authenticate).execute(KEY);
		assertThat(output).doesNotContain(KEY);
	}

	@Test
	void passes_the_raw_header_to_the_use_case() throws Exception {
		run(request(null), new MockFilterChain());
		run(request(KEY), new MockFilterChain());

		verify(authenticate).execute(null);
		verify(authenticate).execute(KEY);
	}

	@Test
	void a_rejected_request_does_not_continue_and_its_body_is_not_read() throws Exception {
		MockHttpServletRequest request = request(KEY);
		request.setContent("{\"prompt\": \"S3cr3t\"}".getBytes(StandardCharsets.UTF_8));
		MockFilterChain chain = new MockFilterChain();

		run(request, chain);

		assertThat(chain.getRequest()).isNull();
		assertThat(request.getInputStream().available()).isPositive();
	}

	@Test
	void a_valid_key_sets_the_owner_and_continues(CapturedOutput output) throws Exception {
		when(authenticate.execute(KEY)).thenReturn(Optional.of(OWNER));
		MockHttpServletRequest request = request(KEY);
		MockFilterChain chain = new MockFilterChain();

		MockHttpServletResponse response = run(request, chain);

		assertThat(chain.getRequest()).isNotNull();
		assertThat(request.getAttribute(ApiKeyFilter.OWNER)).isEqualTo(OWNER);
		assertThat(response.getStatus()).isEqualTo(200);
		assertThat(output).doesNotContain(KEY);
	}

	private MockHttpServletResponse run(MockHttpServletRequest request, MockFilterChain chain) throws Exception {
		MockHttpServletResponse response = new MockHttpServletResponse();
		filter.doFilter(request, response, chain);
		return response;
	}

	private static MockHttpServletRequest request(String key) {
		MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/ingest");
		if (key != null) {
			request.addHeader("X-API-Key", key);
		}
		return request;
	}

}
