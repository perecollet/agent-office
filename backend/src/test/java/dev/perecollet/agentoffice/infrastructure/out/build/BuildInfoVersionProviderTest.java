package dev.perecollet.agentoffice.infrastructure.out.build;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Properties;

import dev.perecollet.agentoffice.domain.model.AppVersion;
import org.junit.jupiter.api.Test;
import org.springframework.boot.info.BuildProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class BuildInfoVersionProviderTest {

	private final ApplicationContextRunner context = new ApplicationContextRunner()
		.withBean(BuildInfoVersionProvider.class);

	@Test
	void reads_the_version_from_the_build_info() {
		Properties properties = new Properties();
		properties.setProperty("version", "1.2.3");

		context.withBean(BuildProperties.class, () -> new BuildProperties(properties))
			.run(ctx -> assertThat(ctx.getBean(BuildInfoVersionProvider.class).current())
				.isEqualTo(new AppVersion("1.2.3")));
	}

	@Test
	void falls_back_to_dev_without_build_info() {
		context.run(ctx -> assertThat(ctx.getBean(BuildInfoVersionProvider.class).current())
			.isEqualTo(new AppVersion("dev")));
	}

}
