package dev.perecollet.agentoffice.application;

import java.util.List;

import dev.perecollet.agentoffice.domain.model.ApiKey;
import dev.perecollet.agentoffice.domain.model.OwnerId;
import dev.perecollet.agentoffice.domain.port.ApiKeyRepository;
import org.springframework.stereotype.Service;

/** Stub for #33. */
@Service
public class ListApiKeys {

	private final ApiKeyRepository keys;

	public ListApiKeys(ApiKeyRepository keys) {
		this.keys = keys;
	}

	public List<ApiKey> execute(OwnerId owner) {
		throw new UnsupportedOperationException("Not implemented: #33");
	}

}
