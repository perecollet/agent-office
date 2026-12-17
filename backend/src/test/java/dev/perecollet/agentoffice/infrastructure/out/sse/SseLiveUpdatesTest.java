package dev.perecollet.agentoffice.infrastructure.out.sse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import dev.perecollet.agentoffice.domain.model.HookEvent;
import dev.perecollet.agentoffice.domain.model.OwnerId;
import dev.perecollet.agentoffice.domain.model.StoredEvent;
import dev.perecollet.agentoffice.domain.port.EventStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Timeout(10)
class SseLiveUpdatesTest {

	private static final OwnerId OWNER = new OwnerId(UUID.randomUUID());
	private static final StoredEvent EVENT = new StoredEvent(7, new HookEvent(UUID.randomUUID(), "Stop", Instant.EPOCH,
			"session", "project", null, null, null, null, null, null, null, null));
	private static final String SENT = "event 7";
	private static final String KEEP_ALIVE = "keep-alive";
	private static final String CLOSED = "closed";

	/** Events that are stored and not read yet. The streams of a test share it, so most tests open only one. */
	private final BlockingQueue<StoredEvent> stored = new LinkedBlockingQueue<>();

	private SseLiveUpdates updates = new SseLiveUpdates(Duration.ofMinutes(1));

	@AfterEach
	void close() {
		updates.closeAll();
	}

	@Test
	void sends_the_stored_events_first_and_the_new_ones_after_each_publish() throws Exception {
		stored.add(EVENT);
		FakeStream stream = subscribe("session", this::read);

		assertThat(stream.next()).isEqualTo(KEEP_ALIVE); // opens the response before there is any event
		assertThat(stream.next()).isEqualTo(SENT);

		for (int i = 0; i < 3; i++) {
			stored.add(EVENT);
			updates.publish(OWNER, "session");
			assertThat(stream.next()).isEqualTo(SENT);
		}
	}

	@Test
	void sends_an_event_recorded_while_it_reads_the_previous_ones() throws Exception {
		AtomicInteger reads = new AtomicInteger();
		FakeStream stream = subscribe("session", () -> {
			if (reads.getAndIncrement() > 0) {
				return List.of(EVENT);
			}
			updates.publish(OWNER, "session"); // too late for this read
			return List.of();
		});

		assertThat(stream.next()).isEqualTo(KEEP_ALIVE);
		assertThat(stream.next()).isEqualTo(SENT);
	}

	@Test
	void waits_for_the_commit_to_tell_the_streams() throws Exception {
		FakeStream stream = subscribe("session", this::read);
		assertThat(stream.next()).isEqualTo(KEEP_ALIVE);

		TransactionSynchronizationManager.initSynchronization();
		try {
			stored.add(EVENT);
			updates.publish(OWNER, "session");
			assertThat(stream.received.poll(200, TimeUnit.MILLISECONDS)).isNull();

			TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
			assertThat(stream.next()).isEqualTo(SENT);
		}
		finally {
			TransactionSynchronizationManager.clearSynchronization();
		}
	}

	@Test
	void only_tells_the_streams_of_the_session_and_the_owner() throws Exception {
		updates = new SseLiveUpdates(Duration.ofMillis(20));
		AtomicInteger reads = new AtomicInteger();
		FakeStream stream = subscribe("session", () -> {
			reads.incrementAndGet();
			return List.of();
		});
		assertThat(stream.next()).isEqualTo(KEEP_ALIVE);

		updates.publish(OWNER, "other");
		updates.publish(new OwnerId(UUID.randomUUID()), "session");

		// A stream that is told reads again before its next keep-alive.
		for (int i = 0; i < 3; i++) {
			assertThat(stream.next()).isEqualTo(KEEP_ALIVE);
		}
		assertThat(reads).hasValue(1);
	}

	@Test
	void removes_a_stream_that_fails_and_keeps_the_others() throws Exception {
		FakeStream healthy = subscribe("session", this::read);
		assertThat(healthy.next()).isEqualTo(KEEP_ALIVE);
		FakeStream broken = new FakeStream() {
			@Override
			public void send(StoredEvent event) {
				throw new IllegalStateException("The client is gone");
			}
		};
		updates.subscribe(OWNER, "session", () -> List.of(EVENT), broken);

		assertThat(broken.next()).isEqualTo(KEEP_ALIVE);
		assertThat(broken.next()).isEqualTo(CLOSED);
		await().until(() -> updates.openConnections() == 1);

		stored.add(EVENT);
		updates.publish(OWNER, "session");
		assertThat(healthy.next()).isEqualTo(SENT);
	}

	@Test
	void closes_a_stream_whose_events_cannot_be_read_so_that_the_client_reconnects() throws Exception {
		FakeStream stream = subscribe("session", () -> {
			throw new IllegalStateException("No database");
		});

		assertThat(stream.next()).isEqualTo(KEEP_ALIVE);
		assertThat(stream.next()).isEqualTo(CLOSED);
		await().until(() -> updates.openConnections() == 0);
	}

	@Test
	void a_slow_stream_does_not_block_the_publisher_or_the_others() throws Exception {
		CountDownLatch blocked = new CountDownLatch(1);
		FakeStream slow = new FakeStream() {
			@Override
			public void send(StoredEvent event) {
				blocked.countDown();
				sleepForever();
			}
		};
		updates.subscribe(OWNER, "session", () -> List.of(EVENT), slow);
		blocked.await();
		FakeStream healthy = subscribe("session", this::read);
		assertThat(healthy.next()).isEqualTo(KEEP_ALIVE);

		stored.add(EVENT);
		updates.publish(OWNER, "session");

		assertThat(healthy.next()).isEqualTo(SENT);
	}

	@Test
	void keeps_an_idle_stream_alive_until_the_client_is_gone() throws Exception {
		updates = new SseLiveUpdates(Duration.ofMillis(20));
		AtomicInteger sent = new AtomicInteger();
		FakeStream stream = new FakeStream() {
			@Override
			public void keepAlive() {
				if (sent.incrementAndGet() > 3) {
					throw new IllegalStateException("The client is gone");
				}
				super.keepAlive();
			}
		};
		updates.subscribe(OWNER, "session", List::of, stream);

		for (int i = 0; i < 3; i++) {
			assertThat(stream.next()).isEqualTo(KEEP_ALIVE);
		}
		assertThat(stream.next()).isEqualTo(CLOSED);
		await().until(() -> updates.openConnections() == 0);
	}

	@Test
	void closes_every_stream_on_shutdown() throws Exception {
		FakeStream stream = subscribe("session", this::read);
		assertThat(stream.next()).isEqualTo(KEEP_ALIVE);

		updates.closeAll();

		assertThat(stream.next()).isEqualTo(CLOSED);
		await().until(() -> updates.openConnections() == 0);
	}

	private FakeStream subscribe(String sessionId, Supplier<List<StoredEvent>> newEvents) {
		FakeStream stream = new FakeStream();
		updates.subscribe(OWNER, sessionId, newEvents, stream);
		return stream;
	}

	private List<StoredEvent> read() {
		StoredEvent event = stored.poll();
		return event != null ? List.of(event) : List.of();
	}

	private static void sleepForever() {
		try {
			Thread.sleep(Duration.ofDays(1));
		}
		catch (InterruptedException ex) {
			throw new IllegalStateException(ex);
		}
	}

	private static class FakeStream implements EventStream {

		final BlockingQueue<String> received = new LinkedBlockingQueue<>();

		@Override
		public void send(StoredEvent event) {
			received.add("event " + event.sequence());
		}

		@Override
		public void keepAlive() {
			received.add(KEEP_ALIVE);
		}

		@Override
		public void close() {
			received.add(CLOSED);
		}

		String next() throws InterruptedException {
			return received.poll(5, TimeUnit.SECONDS);
		}

	}

}
