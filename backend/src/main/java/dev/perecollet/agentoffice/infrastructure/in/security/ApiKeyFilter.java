package dev.perecollet.agentoffice.infrastructure.in.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

import dev.perecollet.agentoffice.domain.model.OwnerId;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistration;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** Checks the single API key of the configuration. Keys per user come in milestone 2. */
@Component
@FilterRegistration(urlPatterns = "/api/ingest", order = 0)
public class ApiKeyFilter extends OncePerRequestFilter {

	/** Request attribute with the {@link OwnerId} of the key. */
	public static final String OWNER = "agent-office.owner";

	private static final Logger log = LoggerFactory.getLogger(ApiKeyFilter.class);

	private final byte[] expectedKey;

	ApiKeyFilter(@Value("${agent-office.ingest.api-key}") String expectedKey) {
		this.expectedKey = expectedKey.getBytes(StandardCharsets.UTF_8);
		if (expectedKey.isBlank()) {
			log.warn("AGENT_OFFICE_API_KEY is not set: every event will be rejected");
		}
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		if (isValid(request.getHeader("X-API-Key"))) {
			request.setAttribute(OWNER, OwnerId.SINGLE);
			chain.doFilter(request, response);
		}
		else {
			response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
		}
	}

	private boolean isValid(String key) {
		// isEqual takes the same time wherever the first difference is.
		return key != null && !key.isBlank()
				&& MessageDigest.isEqual(key.getBytes(StandardCharsets.UTF_8), expectedKey);
	}

}
