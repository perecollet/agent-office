package dev.perecollet.agentoffice.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import dev.perecollet.agentoffice.domain.model.AppVersion;
import dev.perecollet.agentoffice.domain.port.AppVersionProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class GetAppVersionTest {

	@Mock
	private AppVersionProvider provider;

	@InjectMocks
	private GetAppVersion getAppVersion;

	@Test
	void returns_the_version_given_by_the_port() {
		AppVersion version = new AppVersion("1.2.3");
		when(provider.current()).thenReturn(version);

		assertThat(getAppVersion.execute()).isEqualTo(version);
	}

}
