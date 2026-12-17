package dev.perecollet.agentoffice.domain.model;

import java.util.UUID;

public record OwnerId(UUID value) {

	/** Owns everything until milestone 2, where the first real user must take this id to keep the data. */
	public static final OwnerId SINGLE = new OwnerId(UUID.fromString("7d0c3f0e-5f0b-4b8e-9c53-3a1f6f2f9b10"));

}
