package dev.perecollet.agentoffice.domain.model;

import java.util.Collection;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/** The GitHub logins that can log in, compared ignoring case. Nobody can if it is empty. */
public class LoginAllowlist {

	private final Set<String> logins;

	public LoginAllowlist(Collection<String> logins) {
		this.logins = logins.stream().map(LoginAllowlist::normalize).filter(login -> !login.isEmpty())
			.collect(Collectors.toUnmodifiableSet());
	}

	public boolean allows(String login) {
		return login != null && logins.contains(normalize(login));
	}

	public boolean isEmpty() {
		return logins.isEmpty();
	}

	private static String normalize(String login) {
		return login.strip().toLowerCase(Locale.ROOT);
	}

}
