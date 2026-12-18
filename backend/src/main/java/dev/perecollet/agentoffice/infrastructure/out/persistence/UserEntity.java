package dev.perecollet.agentoffice.infrastructure.out.persistence;

import java.util.UUID;

import dev.perecollet.agentoffice.domain.model.OwnerId;
import dev.perecollet.agentoffice.domain.model.User;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Rows are inserted with SQL, see {@link UserJpaRepository}. Only the login changes. */
@Entity
@Table(name = "users")
class UserEntity {

	@Id
	UUID id;

	Long githubId;

	String login;

	User toDomain() {
		return new User(new OwnerId(id), githubId, login);
	}

}
