package dev.perecollet.agentoffice.infrastructure.out.persistence;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface UserJpaRepository extends JpaRepository<UserEntity, UUID> {

	Optional<UserEntity> findByGithubId(long githubId);

	/** Clears the context, because the entity of the claimed row would be out of date. */
	@Modifying(clearAutomatically = true)
	@Query(nativeQuery = true, value = """
			update users set github_id = :githubId, login = :login
			where id = :ownerId and github_id is null
			""")
	int claim(UUID ownerId, long githubId, String login);

	@Modifying(clearAutomatically = true)
	@Query(nativeQuery = true, value = """
			insert into users (id, github_id, login) values (:id, :githubId, :login)
			on conflict (github_id) do nothing
			""")
	void insertIfAbsent(UUID id, long githubId, String login);

}
