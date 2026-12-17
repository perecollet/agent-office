package dev.perecollet.agentoffice.infrastructure.out.persistence;

import java.util.UUID;

import dev.perecollet.agentoffice.domain.model.OwnerId;
import dev.perecollet.agentoffice.domain.model.Project;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Read only: rows are inserted with SQL, see {@link ProjectJpaRepository}. */
@Entity
@Table(name = "projects")
class ProjectEntity {

	@Id
	Long id;

	UUID ownerId;

	String name;

	Project toDomain() {
		return new Project(new OwnerId(ownerId), name);
	}

}
