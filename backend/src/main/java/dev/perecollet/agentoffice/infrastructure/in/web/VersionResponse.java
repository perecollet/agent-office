package dev.perecollet.agentoffice.infrastructure.in.web;

import dev.perecollet.agentoffice.domain.model.AppVersion;

record VersionResponse(String version) {

	static VersionResponse from(AppVersion version) {
		return new VersionResponse(version.value());
	}

}
