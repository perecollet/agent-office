package dev.perecollet.agentoffice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import javax.sql.DataSource;

import dev.perecollet.agentoffice.domain.model.OwnerId;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

@IntegrationTest
class DatabaseMigrationTest {

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private DataSource dataSource;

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

	/** In a schema of its own, so that the real one keeps its data. */
	@Test
	void the_users_migration_keeps_the_projects_that_were_already_there() {
		Flyway.configure().dataSource(dataSource).schemas("before_users").target("2").load().migrate();
		try {
			jdbc.update("insert into before_users.projects (owner_id, name) values (?, 'old')", OwnerId.SINGLE.value());

			Flyway.configure().dataSource(dataSource).schemas("before_users").load().migrate();

			assertThat(jdbc.queryForObject("select count(*) from before_users.projects where owner_id = ?", Long.class,
					OwnerId.SINGLE.value())).isEqualTo(1);
			assertThat(jdbc.queryForObject("select github_id is null and login is null from before_users.users where id = ?",
					Boolean.class, OwnerId.SINGLE.value())).isTrue();
			assertThatThrownBy(() -> jdbc.update("insert into before_users.projects (owner_id, name) values (?, 'x')",
					UUID.randomUUID())).isInstanceOf(DataIntegrityViolationException.class);
		}
		finally {
			jdbc.execute("drop schema before_users cascade");
		}
	}

}
