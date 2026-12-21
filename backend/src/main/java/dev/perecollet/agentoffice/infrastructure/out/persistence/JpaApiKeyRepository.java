package dev.perecollet.agentoffice.infrastructure.out.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import dev.perecollet.agentoffice.domain.model.ApiKey;
import dev.perecollet.agentoffice.domain.model.ApiKeyId;
import dev.perecollet.agentoffice.domain.model.OwnerId;
import dev.perecollet.agentoffice.domain.port.ApiKeyRepository;
import org.springframework.stereotype.Component;

/** Stub for #33: signatures only, without entity or table. */
@Component
class JpaApiKeyRepository implements ApiKeyRepository {

	@Override
	public void create(ApiKey key) {
		throw new UnsupportedOperationException("Not implemented: #33");
	}

	@Override
	public List<ApiKey> findAll(OwnerId owner) {
		throw new UnsupportedOperationException("Not implemented: #33");
	}

	@Override
	public Optional<ApiKey> find(OwnerId owner, ApiKeyId id) {
		throw new UnsupportedOperationException("Not implemented: #33");
	}

	@Override
	public Optional<ApiKey> findByHash(String hash) {
		throw new UnsupportedOperationException("Not implemented: #33");
	}

	@Override
	public void revoke(ApiKeyId id, Instant at) {
		throw new UnsupportedOperationException("Not implemented: #33");
	}

}
