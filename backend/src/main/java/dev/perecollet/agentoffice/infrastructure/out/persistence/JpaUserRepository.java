package dev.perecollet.agentoffice.infrastructure.out.persistence;

import java.util.Optional;

import dev.perecollet.agentoffice.domain.model.OwnerId;
import dev.perecollet.agentoffice.domain.model.User;
import dev.perecollet.agentoffice.domain.port.UserRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Transactional
class JpaUserRepository implements UserRepository {

	private final UserJpaRepository users;

	JpaUserRepository(UserJpaRepository users) {
		this.users = users;
	}

	@Override
	@Transactional(readOnly = true)
	public Optional<User> findByGithubId(long githubId) {
		return users.findByGithubId(githubId).map(UserEntity::toDomain);
	}

	@Override
	public Optional<User> findById(OwnerId id) {
		throw new UnsupportedOperationException("Not implemented: #33");
	}

	@Override
	public boolean claimSingleOwner(long githubId, String login) {
		return users.claim(OwnerId.SINGLE.value(), githubId, login) == 1;
	}

	@Override
	public User create(User user) {
		users.insertIfAbsent(user.id().value(), user.githubId(), user.login());
		return findByGithubId(user.githubId()).orElseThrow();
	}

	@Override
	public void updateLogin(OwnerId id, String login) {
		users.findById(id.value()).orElseThrow().login = login;
	}

}
