package dev.perecollet.agentoffice.infrastructure.in.web;

import dev.perecollet.agentoffice.application.GetAppVersion;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/version")
class VersionController {

	private final GetAppVersion getAppVersion;

	VersionController(GetAppVersion getAppVersion) {
		this.getAppVersion = getAppVersion;
	}

	@GetMapping
	VersionResponse get() {
		return VersionResponse.from(getAppVersion.execute());
	}

}
