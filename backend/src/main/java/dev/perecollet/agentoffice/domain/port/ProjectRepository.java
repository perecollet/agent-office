package dev.perecollet.agentoffice.domain.port;

import java.util.Optional;

import dev.perecollet.agentoffice.domain.model.OwnerId;
import dev.perecollet.agentoffice.domain.model.Project;

public interface ProjectRepository {

	Optional<Project> find(OwnerId owner, String name);

	/** Does nothing if the project already exists, because events arrive in parallel. */
	void create(Project project);

}
