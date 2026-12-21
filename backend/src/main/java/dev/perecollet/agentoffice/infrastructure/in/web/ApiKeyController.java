package dev.perecollet.agentoffice.infrastructure.in.web;

import dev.perecollet.agentoffice.application.CreateApiKey;
import dev.perecollet.agentoffice.application.ListApiKeys;
import dev.perecollet.agentoffice.application.RevokeApiKey;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Stub for #33: no handlers yet. */
@RestController
@RequestMapping("/api/keys")
class ApiKeyController {

	private final CreateApiKey createApiKey;

	private final ListApiKeys listApiKeys;

	private final RevokeApiKey revokeApiKey;

	ApiKeyController(CreateApiKey createApiKey, ListApiKeys listApiKeys, RevokeApiKey revokeApiKey) {
		this.createApiKey = createApiKey;
		this.listApiKeys = listApiKeys;
		this.revokeApiKey = revokeApiKey;
	}

}
