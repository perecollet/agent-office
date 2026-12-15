package dev.perecollet.agentoffice;

import org.springframework.boot.SpringApplication;

public class TestAgentOfficeApplication {

	public static void main(String[] args) {
		SpringApplication.from(AgentOfficeApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}
