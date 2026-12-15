package dev.perecollet.agentoffice.domain.port;

import dev.perecollet.agentoffice.domain.model.AppVersion;

public interface AppVersionProvider {

	AppVersion current();

}
