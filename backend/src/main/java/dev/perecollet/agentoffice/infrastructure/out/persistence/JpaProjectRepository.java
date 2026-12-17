package dev.perecollet.agentoffice.infrastructure.out.persistence;

import java.util.Optional;

import dev.perecollet.agentoffice.domain.model.OwnerId;
import dev.perecollet.agentoffice.domain.model.Project;
import dev.perecollet.agentoffice.domain.port.ProjectRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Transactional
class JpaProjectRepository implements ProjectRepository {

	private final ProjectJpaRepository projects;

	JpaProjectRepository(ProjectJpaRepository projects) {
		this.projects = projects;
	}

	@Override
	public Optional<Project> find(OwnerId owner, String name) {
		return projects.findByOwnerIdAndName(owner.value(), name).map(ProjectEntity::toDomain);
	}

	@Override
	public void create(Project project) {
		projects.insertIfAbsent(project.owner().value(), project.name());
	}

}
