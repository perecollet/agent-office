package dev.perecollet.agentoffice.infrastructure.in.web;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Duration;
import java.util.Arrays;

import org.springframework.boot.autoconfigure.web.WebProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.util.DigestUtils;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Spring Boot dates every file of the jar 1980-02-01, so the default Last-Modified never changes and a browser
 * keeps an old page for ever. The page is revalidated by the hash of its content instead. Files in /assets carry a
 * hash in their name, so they can be kept for a year. Everything else, such as /favicon.svg, is revalidated too.
 */
@Configuration(proxyBeanMethods = false)
class StaticFilesConfiguration implements WebMvcConfigurer {

	private final String[] locations;

	StaticFilesConfiguration(WebProperties properties) {
		this.locations = properties.getResources().getStaticLocations();
	}

	@Override
	public void addResourceHandlers(ResourceHandlerRegistry registry) {
		registry.addResourceHandler("/assets/**")
				.addResourceLocations(Arrays.stream(locations).map(location -> location + "assets/").toArray(String[]::new))
				.setCacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable())
				.setUseLastModified(false);
		// The hash only detects changes, it protects nothing.
		registry.addResourceHandler("/**")
				.addResourceLocations(locations)
				.setCacheControl(CacheControl.noCache())
				.setUseLastModified(false)
				.setEtagGenerator(StaticFilesConfiguration::etagOf);
	}

	static String etagOf(Resource file) {
		try {
			return '"' + DigestUtils.md5DigestAsHex(file.getContentAsByteArray()) + '"';
		}
		catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

}
