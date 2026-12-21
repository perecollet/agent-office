package dev.perecollet.agentoffice.domain.port;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import dev.perecollet.agentoffice.domain.model.ApiKey;
import dev.perecollet.agentoffice.domain.model.ApiKeyId;
import dev.perecollet.agentoffice.domain.model.OwnerId;

public interface ApiKeyRepository {

	void create(ApiKey key);

	/** The newest first. */
	List<ApiKey> findAll(OwnerId owner);

	/** Empty if the key belongs to another owner. */
	Optional<ApiKey> find(OwnerId owner, ApiKeyId id);

	Optional<ApiKey> findByHash(String hash);

	/** Only sets the date if the key is still active: the first date wins. */
	void revoke(ApiKeyId id, Instant at);

}
