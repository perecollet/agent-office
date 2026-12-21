package dev.perecollet.agentoffice.infrastructure;

import java.time.Clock;
import java.time.Duration;

import dev.perecollet.agentoffice.domain.model.IdleLimit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class SessionConfiguration {

	@Bean
	Clock clock() {
		return Clock.systemUTC();
	}

	@Bean
	IdleLimit sessionIdleLimit(@Value("${agent-office.sessions.idle-limit}") Duration idleLimit) {
		return new IdleLimit(idleLimit);
	}

}
