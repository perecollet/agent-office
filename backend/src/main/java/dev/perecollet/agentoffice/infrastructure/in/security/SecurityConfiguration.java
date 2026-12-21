package dev.perecollet.agentoffice.infrastructure.in.security;

import static org.springframework.security.config.http.SessionCreationPolicy.STATELESS;

import java.util.List;

import dev.perecollet.agentoffice.application.LogIn;
import dev.perecollet.agentoffice.domain.model.LoginAllowlist;
import jakarta.servlet.DispatcherType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.HeadersConfigurer;
import org.springframework.security.oauth2.client.endpoint.OAuth2AccessTokenResponseClient;
import org.springframework.security.oauth2.client.endpoint.OAuth2AuthorizationCodeGrantRequest;
import org.springframework.security.oauth2.client.endpoint.RestClientAuthorizationCodeTokenResponseClient;
import org.springframework.security.oauth2.core.OAuth2AuthorizationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;

@Configuration(proxyBeanMethods = false)
public class SecurityConfiguration {

	private static final Logger log = LoggerFactory.getLogger(SecurityConfiguration.class);

	@Bean
	LoginAllowlist loginAllowlist(@Value("${agent-office.login.allowed}") List<String> logins) {
		LoginAllowlist allowlist = new LoginAllowlist(logins);
		if (allowlist.isEmpty()) {
			log.warn("AGENT_OFFICE_ALLOWED_LOGINS is not set: nobody can log in");
		}
		return allowlist;
	}

	/**
	 * The hook has no login. ApiKeyFilter and IngestBodyLimitFilter check the key, and without a session or
	 * a CSRF token a request with a good key is never rejected here.
	 */
	@Bean
	@Order(1)
	SecurityFilterChain ingest(HttpSecurity http) {
		return http.securityMatcher("/api/ingest")
			.authorizeHttpRequests(requests -> requests.anyRequest().permitAll())
			.csrf(csrf -> csrf.disable())
			.headers(SecurityConfiguration::securityHeaders)
			.sessionManagement(session -> session.sessionCreationPolicy(STATELESS))
			.build();
	}

	/**
	 * Everything else needs a login with GitHub, and the page and the browser never get a redirect from the API.
	 * <p>
	 * The session cookie is {@code JSESSIONID}. The CSRF token is the cookie {@code XSRF-TOKEN}, which the page
	 * reads, and the page sends it back in the header {@code X-XSRF-TOKEN} on every change. Any request without
	 * the cookie gets a new one, so after the login and the logout the next request, even a 401, brings a fresh
	 * token.
	 */
	@Bean
	@Order(2)
	SecurityFilterChain browser(HttpSecurity http, LogIn logIn) {
		return http
			.authorizeHttpRequests(requests -> requests
				// Without ASYNC, closing a stream after the logout fails the dispatch that ends it. Without ERROR,
				// a 404 turns into a 401.
				.dispatcherTypeMatchers(DispatcherType.ASYNC, DispatcherType.ERROR).permitAll()
				// Only the liveness probe, which is all that the health check of the container uses.
				.requestMatchers("/", "/index.html", "/favicon.svg", "/assets/**", "/api/version",
						"/actuator/health/liveness")
				.permitAll()
				.anyRequest().authenticated())
			// A 401 for everything, also for the page: the login starts at /oauth2/authorization/github.
			.exceptionHandling(
					handling -> handling.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
			// Otherwise the login would send the browser back to the API call that failed, and every 401 would
			// start a session.
			.requestCache(cache -> cache.disable())
			.csrf(csrf -> csrf.spa().csrfTokenRepository(csrfCookies()))
			.addFilterAfter(new CsrfCookieFilter(), CsrfFilter.class)
			.headers(SecurityConfiguration::securityHeaders)
			.logout(logout -> logout
				.logoutSuccessHandler(new HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT)))
			.oauth2Login(login -> login
				.tokenEndpoint(token -> token.accessTokenResponseClient(tokenClient()))
				.userInfoEndpoint(user -> user.userService(new GithubUserService(logIn)))
				.failureHandler(new LoginFailureHandler()))
			.build();
	}

	/** Not Secure by hand: the repository sets it when the request is https, so http://localhost still works. */
	private static CookieCsrfTokenRepository csrfCookies() {
		var repository = CookieCsrfTokenRepository.withHttpOnlyFalse();
		repository.setCookieCustomizer(cookie -> cookie.sameSite("Lax"));
		return repository;
	}

	/**
	 * The defaults of Spring (nosniff, no framing, no-store when the app sets no cache header, HSTS over https)
	 * plus a policy that only allows what the page loads from its own origin. There is no form-action: Chrome
	 * applies it to the redirect of the login to github.com.
	 */
	private static void securityHeaders(HeadersConfigurer<HttpSecurity> headers) {
		headers
			.contentSecurityPolicy(csp -> csp.policyDirectives(
					"default-src 'self'; base-uri 'self'; object-src 'none'; frame-ancestors 'none'"))
			.referrerPolicy(referrer -> referrer.policy(ReferrerPolicy.SAME_ORIGIN));
	}

	/** Without this, an error of GitHub that is not in the format of OAuth is a 500 instead of a failed login. */
	private static OAuth2AccessTokenResponseClient<OAuth2AuthorizationCodeGrantRequest> tokenClient() {
		var github = new RestClientAuthorizationCodeTokenResponseClient();
		return request -> {
			try {
				return github.getTokenResponse(request);
			}
			catch (OAuth2AuthorizationException ex) {
				throw ex;
			}
			catch (RuntimeException ex) {
				throw new OAuth2AuthorizationException(new OAuth2Error("invalid_token_response"), ex);
			}
		};
	}

}
