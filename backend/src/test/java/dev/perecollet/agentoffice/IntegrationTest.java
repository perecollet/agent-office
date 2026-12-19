package dev.perecollet.agentoffice;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;

/**
 * Starts the full application against a real Postgres. Tests that add no configuration of their own
 * share one cached context, and therefore one container. GitHub is a fake server, see {@link FakeGithub}.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT,
		properties = { "agent-office.ingest.api-key=" + IntegrationTest.API_KEY,
				"spring.web.resources.static-locations=classpath:/test-static/",
				"agent-office.login.allowed=" + IntegrationTest.ALLOWED_LOGINS })
@AutoConfigureMockMvc
@Import({ TestcontainersConfiguration.class, FakeGithub.class })
public @interface IntegrationTest {

	String API_KEY = "test-key";

	/** Written in mixed case and with spaces, because the list ignores both. */
	String ALLOWED_LOGINS = "Alice, bob";

}
