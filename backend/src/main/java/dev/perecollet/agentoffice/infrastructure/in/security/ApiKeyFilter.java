package dev.perecollet.agentoffice.infrastructure.in.security;

import java.io.IOException;

import dev.perecollet.agentoffice.application.AuthenticateApiKey;
import dev.perecollet.agentoffice.domain.model.OwnerId;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.web.servlet.FilterRegistration;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** Stub for #33. */
@Component
@FilterRegistration(urlPatterns = "/api/ingest", order = 0)
public class ApiKeyFilter extends OncePerRequestFilter {

	/** Request attribute with the {@link OwnerId} of the key. */
	public static final String OWNER = "agent-office.owner";

	ApiKeyFilter(AuthenticateApiKey authenticateApiKey) {
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		// Stub for #33: rejects everything until the use case is wired.
		response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
	}

}
