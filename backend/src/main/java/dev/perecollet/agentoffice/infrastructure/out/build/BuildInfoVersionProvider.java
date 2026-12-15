package dev.perecollet.agentoffice.infrastructure.out.build;

import dev.perecollet.agentoffice.domain.model.AppVersion;
import dev.perecollet.agentoffice.domain.port.AppVersionProvider;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.info.BuildProperties;
import org.springframework.stereotype.Component;

/**
 * Reads the version Maven writes to {@code META-INF/build-info.properties}. That file is missing
 * when an IDE compiles the project without Maven, hence the fallback.
 */
@Component
class BuildInfoVersionProvider implements AppVersionProvider {

	private static final String FALLBACK = "dev";

	private final AppVersion version;

	BuildInfoVersionProvider(ObjectProvider<BuildProperties> buildProperties) {
		BuildProperties properties = buildProperties.getIfAvailable();
		this.version = new AppVersion(properties != null ? properties.getVersion() : FALLBACK);
	}

	@Override
	public AppVersion current() {
		return version;
	}

}
