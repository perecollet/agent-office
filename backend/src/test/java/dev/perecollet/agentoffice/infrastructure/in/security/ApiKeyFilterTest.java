package dev.perecollet.agentoffice.infrastructure.in.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class ApiKeyFilterTest {

	@Test
	void rejects_an_empty_key_when_none_is_configured() throws Exception {
		MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/ingest");
		request.addHeader("X-API-Key", "");
		MockHttpServletResponse response = new MockHttpServletResponse();
		MockFilterChain chain = new MockFilterChain();

		new ApiKeyFilter("").doFilter(request, response, chain);

		assertThat(response.getStatus()).isEqualTo(401);
		assertThat(chain.getRequest()).isNull();
	}

}
