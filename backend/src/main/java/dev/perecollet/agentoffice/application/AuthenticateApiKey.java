package dev.perecollet.agentoffice.application;

import java.util.Optional;

import dev.perecollet.agentoffice.domain.model.LoginAllowlist;
import dev.perecollet.agentoffice.domain.model.OwnerId;
import dev.perecollet.agentoffice.domain.port.ApiKeyRepository;
import dev.perecollet.agentoffice.domain.port.UserRepository;
import org.springframework.stereotype.Service;

/** Stub for #33. */
@Service
public class AuthenticateApiKey {

	private final ApiKeyRepository keys;

	private final UserRepository users;

	private final LoginAllowlist allowlist;

	public AuthenticateApiKey(ApiKeyRepository keys, UserRepository users, LoginAllowlist allowlist) {
		this.keys = keys;
		this.users = users;
		this.allowlist = allowlist;
	}

	public Optional<OwnerId> execute(String key) {
		throw new UnsupportedOperationException("Not implemented: #33");
	}

}
