package dev.perecollet.agentoffice.infrastructure.in.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicLong;

import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletInputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.util.unit.DataSize;

class IngestBodyLimitFilterTest {

	private static final int LIMIT = 64 * 1024;

	private final IngestBodyLimitFilter filter = new IngestBodyLimitFilter(DataSize.ofKilobytes(64));
	private final MockHttpServletResponse response = new MockHttpServletResponse();
	private final MockFilterChain chain = new MockFilterChain();

	@ParameterizedTest
	@ValueSource(booleans = { true, false })
	void lets_a_body_of_exactly_the_limit_through_and_serves_it_again(boolean withContentLength) throws Exception {
		byte[] body = body(LIMIT);

		filter.doFilter(request(body, withContentLength), response, chain);

		assertThat(response.getStatus()).isEqualTo(200);
		assertThat(chain.getRequest()).isNotNull();
		assertThat(chain.getRequest().getInputStream().readAllBytes()).isEqualTo(body);
		assertThat(chain.getRequest().getContentLengthLong()).isEqualTo(LIMIT);

		// a new pass, now through the reader
		MockFilterChain second = new MockFilterChain();
		filter.doFilter(request(body, withContentLength), new MockHttpServletResponse(), second);
		assertThat(second.getRequest().getReader().readLine()).isEqualTo(new String(body, StandardCharsets.UTF_8));
	}

	@ParameterizedTest
	@ValueSource(booleans = { true, false })
	void rejects_a_body_one_byte_over_the_limit(boolean withContentLength) throws Exception {
		filter.doFilter(request(body(LIMIT + 1), withContentLength), response, chain);

		assertThat(response.getStatus()).isEqualTo(413);
		assertThat(response.getContentAsByteArray()).isEmpty();
		assertThat(chain.getRequest()).isNull();
	}

	@Test
	void reads_no_more_than_the_limit_plus_one_of_a_huge_chunked_body() throws Exception {
		AtomicLong read = new AtomicLong();
		MockHttpServletRequest request = new WithoutLength(counting(10L * 1024 * 1024, read));

		filter.doFilter(request, response, chain);

		assertThat(response.getStatus()).isEqualTo(413);
		assertThat(chain.getRequest()).isNull();
		assertThat(read.get()).isLessThanOrEqualTo(LIMIT + 1);
	}

	@Test
	void does_not_read_the_body_when_the_declared_length_is_over_the_limit() throws Exception {
		AtomicLong read = new AtomicLong();
		MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/ingest") {
			@Override
			public long getContentLengthLong() {
				return LIMIT + 1;
			}

			@Override
			public ServletInputStream getInputStream() {
				return counting(LIMIT + 1, read);
			}
		};

		filter.doFilter(request, response, chain);

		assertThat(response.getStatus()).isEqualTo(413);
		assertThat(response.getContentAsByteArray()).isEmpty();
		assertThat(chain.getRequest()).isNull();
		assertThat(read.get()).isZero();
	}

	@ParameterizedTest
	@ValueSource(longs = { 0, Integer.MAX_VALUE, Integer.MAX_VALUE + 1L })
	void rejects_a_limit_it_cannot_enforce(long bytes) {
		assertThatIllegalArgumentException().isThrownBy(() -> new IngestBodyLimitFilter(DataSize.ofBytes(bytes)));
	}

	private static byte[] body(int size) {
		byte[] body = new byte[size];
		Arrays.fill(body, (byte) 'a');
		return body;
	}

	private static MockHttpServletRequest request(byte[] body, boolean withContentLength) {
		if (withContentLength) {
			MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/ingest");
			request.setContent(body);
			return request;
		}
		return new WithoutLength(new ByteArrayInputStream(body));
	}

	private static ServletInputStream counting(long size, AtomicLong read) {
		return servletStream(new InputStream() {
			private long left = size;

			@Override
			public int read() {
				if (left == 0) {
					return -1;
				}
				left--;
				read.incrementAndGet();
				return 'a';
			}
		});
	}

	private static ServletInputStream servletStream(InputStream in) {
		return new ServletInputStream() {
			@Override
			public int read() throws IOException {
				return in.read();
			}

			@Override
			public boolean isFinished() {
				return false;
			}

			@Override
			public boolean isReady() {
				return true;
			}

			@Override
			public void setReadListener(ReadListener listener) {
			}
		};
	}

	/** A chunked request: no Content-Length. */
	private static class WithoutLength extends MockHttpServletRequest {

		private final ServletInputStream stream;

		WithoutLength(InputStream in) {
			super("POST", "/api/ingest");
			this.stream = in instanceof ServletInputStream s ? s : servletStream(in);
		}

		@Override
		public int getContentLength() {
			return -1;
		}

		@Override
		public long getContentLengthLong() {
			return -1;
		}

		@Override
		public ServletInputStream getInputStream() {
			return stream;
		}

	}

}
