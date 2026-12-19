package dev.perecollet.agentoffice.application;

import java.util.UUID;

import dev.perecollet.agentoffice.domain.model.LoginAllowlist;
import dev.perecollet.agentoffice.domain.model.OwnerId;
import dev.perecollet.agentoffice.domain.model.User;
import dev.perecollet.agentoffice.domain.port.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Finds or creates the user of a GitHub login that is on the allowlist. */
@Service
public class LogIn {

	private final LoginAllowlist allowlist;

	private final UserRepository users;

	public LogIn(LoginAllowlist allowlist, UserRepository users) {
		this.allowlist = allowlist;
		this.users = users;
	}

	/** The first user takes the owner of everything recorded before any login, the rest get their own. */
	@Transactional
	public User execute(long githubId, String login) {
		if (!allowlist.allows(login)) {
			throw new LoginNotAllowedException();
		}
		return users.findByGithubId(githubId).map(user -> withLogin(user, login))
			.orElseGet(() -> createUser(githubId, login));
	}

	private User withLogin(User user, String login) {
		if (user.login().equals(login)) {
			return user;
		}
		users.updateLogin(user.id(), login);
		return new User(user.id(), user.githubId(), login);
	}

	private User createUser(long githubId, String login) {
		if (users.claimSingleOwner(githubId, login)) {
			return new User(OwnerId.SINGLE, githubId, login);
		}
		return users.create(new User(new OwnerId(UUID.randomUUID()), githubId, login));
	}

}
