package dev.perecollet.agentoffice.domain.model;

/**
 * Someone who logged in with GitHub. The id of GitHub identifies the user, because the login can change.
 *
 * @param id the owner of the data of this user
 */
public record User(OwnerId id, long githubId, String login) {

	public User {
		if (id == null || login == null || login.isBlank()) {
			throw new IllegalArgumentException("A user needs an id and a login");
		}
	}

}
