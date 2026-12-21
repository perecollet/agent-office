package dev.perecollet.agentoffice.domain.port;

import java.util.Optional;

import dev.perecollet.agentoffice.domain.model.OwnerId;
import dev.perecollet.agentoffice.domain.model.User;

/** Users are recognised by their GitHub id, because the login can change. */
public interface UserRepository {

	Optional<User> findByGithubId(long githubId);

	/** Empty for {@link OwnerId#SINGLE} while nobody has claimed it. */
	Optional<User> findById(OwnerId id);

	/** Makes this GitHub user the owner {@link OwnerId#SINGLE}. Returns false if someone has claimed it already. */
	boolean claimSingleOwner(long githubId, String login);

	/** Returns the stored user, which is another one if a parallel login created it first. */
	User create(User user);

	void updateLogin(OwnerId id, String login);

}
