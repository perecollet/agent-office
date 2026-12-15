package dev.perecollet.agentoffice;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

@IntegrationTest
class DatabaseMigrationTest {

	@Autowired
	private JdbcTemplate jdbc;

	@Test
	void runs_on_postgres_18() {
		assertThat(jdbc.queryForObject("show server_version", String.class)).startsWith("18.");
	}

	@Test
	void flyway_applies_the_baseline_migration() {
		Boolean applied = jdbc.queryForObject(
				"select success from flyway_schema_history where version = '1'", Boolean.class);

		assertThat(applied).isTrue();
	}

}
