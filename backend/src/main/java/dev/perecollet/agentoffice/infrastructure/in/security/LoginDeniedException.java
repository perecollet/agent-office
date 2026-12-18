package dev.perecollet.agentoffice.infrastructure.in.security;

import org.springframework.security.core.AuthenticationException;

/** The GitHub user is not on the allowlist. */
class LoginDeniedException extends AuthenticationException {

	LoginDeniedException() {
		super("The login is not allowed");
	}

}
