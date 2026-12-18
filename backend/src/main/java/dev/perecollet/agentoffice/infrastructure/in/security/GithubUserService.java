package dev.perecollet.agentoffice.infrastructure.in.security;

import dev.perecollet.agentoffice.application.LogIn;
import dev.perecollet.agentoffice.application.LoginNotAllowedException;
import dev.perecollet.agentoffice.domain.model.User;
import org.springframework.security.authentication.InternalAuthenticationServiceException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserService;
import org.springframework.security.oauth2.core.user.OAuth2User;

/** Reads the public profile from GitHub and keeps only the id and the login, never the email. */
class GithubUserService implements OAuth2UserService<OAuth2UserRequest, OAuth2User> {

	private final OAuth2UserService<OAuth2UserRequest, OAuth2User> github = new DefaultOAuth2UserService();

	private final LogIn logIn;

	GithubUserService(LogIn logIn) {
		this.logIn = logIn;
	}

	@Override
	public OAuth2User loadUser(OAuth2UserRequest request) {
		try {
			OAuth2User profile = github.loadUser(request);
			User user = logIn.execute(((Number) profile.getAttribute("id")).longValue(), profile.getAttribute("login"));
			return new LoggedInUser(user.id(), user.login());
		}
		catch (LoginNotAllowedException ex) {
			throw new LoginDeniedException();
		}
		catch (AuthenticationException ex) {
			throw ex;
		}
		catch (RuntimeException ex) {
			throw new InternalAuthenticationServiceException("The login failed", ex);
		}
	}

}
