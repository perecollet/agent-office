package dev.perecollet.agentoffice.application;

import dev.perecollet.agentoffice.domain.model.AppVersion;
import dev.perecollet.agentoffice.domain.port.AppVersionProvider;
import org.springframework.stereotype.Service;

@Service
public class GetAppVersion {

	private final AppVersionProvider provider;

	public GetAppVersion(AppVersionProvider provider) {
		this.provider = provider;
	}

	public AppVersion execute() {
		return provider.current();
	}

}
