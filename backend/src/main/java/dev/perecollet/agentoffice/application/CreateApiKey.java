package dev.perecollet.agentoffice.application;

import java.time.Clock;

import dev.perecollet.agentoffice.domain.model.NewApiKey;
import dev.perecollet.agentoffice.domain.model.OwnerId;
import dev.perecollet.agentoffice.domain.port.ApiKeyRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Stub for #33. */
@Service
public class CreateApiKey {

	private final ApiKeyRepository keys;

	private final Clock clock;

	public CreateApiKey(ApiKeyRepository keys, Clock clock) {
		this.keys = keys;
		this.clock = clock;
	}

	@Transactional
	public NewApiKey execute(OwnerId owner) {
		throw new UnsupportedOperationException("Not implemented: #33");
	}

}
