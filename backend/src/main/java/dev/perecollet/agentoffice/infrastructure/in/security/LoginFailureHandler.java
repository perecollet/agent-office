package dev.perecollet.agentoffice.infrastructure.in.security;

import java.io.IOException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;

/** Sends the browser back to the page, which tells the user what happened. */
class LoginFailureHandler implements AuthenticationFailureHandler {

	private static final Logger log = LoggerFactory.getLogger(LoginFailureHandler.class);

	@Override
	public void onAuthenticationFailure(HttpServletRequest request, HttpServletResponse response,
			AuthenticationException exception) throws IOException {
		if (exception instanceof LoginDeniedException) {
			response.sendRedirect("/?login=denied");
			return;
		}
		// Only the code: the message can carry the body of the response of GitHub.
		log.warn("The login with GitHub failed: {}", reasonOf(exception));
		response.sendRedirect("/?login=failed");
	}

	private static String reasonOf(AuthenticationException exception) {
		return exception instanceof OAuth2AuthenticationException oauth ? oauth.getError().getErrorCode()
				: exception.getClass().getSimpleName();
	}

}
