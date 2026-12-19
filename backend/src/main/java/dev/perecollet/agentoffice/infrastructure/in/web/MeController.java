package dev.perecollet.agentoffice.infrastructure.in.web;

import dev.perecollet.agentoffice.infrastructure.in.security.LoggedInUser;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/me")
class MeController {

	@GetMapping
	MeResponse get(@AuthenticationPrincipal LoggedInUser user) {
		return new MeResponse(user.login());
	}

}
