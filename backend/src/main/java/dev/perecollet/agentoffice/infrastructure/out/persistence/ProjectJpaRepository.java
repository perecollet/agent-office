package dev.perecollet.agentoffice.infrastructure.out.persistence;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface ProjectJpaRepository extends JpaRepository<ProjectEntity, Long> {

	Optional<ProjectEntity> findByOwnerIdAndName(UUID ownerId, String name);

	@Modifying
	@Query(nativeQuery = true, value = """
			insert into projects (owner_id, name) values (:ownerId, :name)
			on conflict (owner_id, name) do nothing
			""")
	void insertIfAbsent(UUID ownerId, String name);

}
