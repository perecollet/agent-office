package dev.perecollet.agentoffice.infrastructure.out.sse;

import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import dev.perecollet.agentoffice.domain.model.OwnerId;
import dev.perecollet.agentoffice.domain.model.StoredEvent;
import dev.perecollet.agentoffice.domain.port.EventStream;
import dev.perecollet.agentoffice.domain.port.LiveUpdates;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * The registry of open connections. Each one has its own virtual thread, which reads the new events and
 * sends them. Publishing only wakes the threads up, so a slow or broken client never delays ingestion.
 */
@Component
class SseLiveUpdates implements LiveUpdates {

	private static final Logger log = LoggerFactory.getLogger(SseLiveUpdates.class);

	private final Set<Connection> connections = ConcurrentHashMap.newKeySet();

	private final ExecutorService threads = Executors.newVirtualThreadPerTaskExecutor();

	private final Duration keepAlive;

	SseLiveUpdates(@Value("${agent-office.stream.keep-alive}") Duration keepAlive) {
		this.keepAlive = keepAlive;
	}

	@Override
	public void publish(OwnerId owner, String sessionId) {
		if (!TransactionSynchronizationManager.isSynchronizationActive()) {
			wakeUp(owner, sessionId);
			return;
		}
		TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
			@Override
			public void afterCommit() {
				wakeUp(owner, sessionId);
			}
		});
	}

	@Override
	public void subscribe(OwnerId owner, String sessionId, Supplier<List<StoredEvent>> newEvents, EventStream stream) {
		threads.execute(() -> feed(new Connection(owner, sessionId, new Semaphore(0)), newEvents, stream));
	}

	/** Runs before the graceful shutdown of the server, which would wait for the open streams. */
	@EventListener(ContextClosedEvent.class)
	void closeAll() {
		threads.shutdownNow();
	}

	int openConnections() {
		return connections.size();
	}

	private void wakeUp(OwnerId owner, String sessionId) {
		for (Connection connection : connections) {
			if (connection.owner().equals(owner) && connection.sessionId().equals(sessionId)) {
				connection.changes().release();
			}
		}
	}

	private void feed(Connection connection, Supplier<List<StoredEvent>> newEvents, EventStream stream) {
		connections.add(connection); // before the first read, to miss no change after it
		try {
			stream.keepAlive(); // the client gets no response headers until something is sent
			while (true) {
				connection.changes().drainPermits(); // before the read, for the same reason
				read(newEvents).forEach(stream::send);
				while (!connection.changes().tryAcquire(keepAlive.toMillis(), TimeUnit.MILLISECONDS)) {
					stream.keepAlive();
				}
			}
		}
		catch (InterruptedException ex) {
			log.debug("Stream closed by the shutdown");
		}
		catch (RuntimeException ex) {
			log.debug("Stream closed", ex); // usually, the client is gone
		}
		finally {
			connections.remove(connection);
			stream.close();
		}
	}

	private static List<StoredEvent> read(Supplier<List<StoredEvent>> newEvents) {
		try {
			return newEvents.get();
		}
		catch (RuntimeException ex) {
			log.warn("Could not read the events of a stream", ex);
			throw ex;
		}
	}

	/** @param changes has permits when the session has changed since the last read */
	private record Connection(OwnerId owner, String sessionId, Semaphore changes) {

	}

}
