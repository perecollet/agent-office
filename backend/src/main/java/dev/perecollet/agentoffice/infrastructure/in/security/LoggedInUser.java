package dev.perecollet.agentoffice.infrastructure.in.security;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import dev.perecollet.agentoffice.domain.model.OwnerId;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.core.user.OAuth2User;

public record LoggedInUser(OwnerId owner, String login) implements OAuth2User {

	@Override
	public Map<String, Object> getAttributes() {
		return Map.of();
	}

	@Override
	public Collection<? extends GrantedAuthority> getAuthorities() {
		return List.of();
	}

	@Override
	public String getName() {
		return login;
	}

}
