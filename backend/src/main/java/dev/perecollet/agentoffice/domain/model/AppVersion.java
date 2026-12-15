package dev.perecollet.agentoffice.domain.model;

public record AppVersion(String value) {

	public AppVersion {
		if (value == null || value.isBlank()) {
			throw new IllegalArgumentException("App version must not be blank");
		}
	}

}
