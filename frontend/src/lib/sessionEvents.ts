import { fetchEvents, streamUrl, type SessionEvent } from './api'

export type ConnectionStatus = 'loading' | 'live' | 'disconnected'

export interface WatchCallbacks {
  onEvents(events: SessionEvent[]): void
  onStatus(status: ConnectionStatus): void
}

const RETRY_MS = 3000

// Loads the snapshot, then follows the stream. Returns a function that closes everything.
export function watchSession(id: string, callbacks: WatchCallbacks): () => void {
  let closed = false
  let lastSequence = 0
  let source: EventSource | undefined
  let timer: ReturnType<typeof setTimeout> | undefined
  const abort = new AbortController()

  function retryLater(action: () => void) {
    timer = setTimeout(action, RETRY_MS)
  }

  function openStream() {
    source = new EventSource(streamUrl(id, lastSequence))
    source.onopen = () => callbacks.onStatus('live')
    source.onmessage = (message) => {
      const event: SessionEvent = JSON.parse(message.data)
      // After a reconnect the server may replay events we already have.
      if (event.sequence <= lastSequence) return
      lastSequence = event.sequence
      callbacks.onEvents([event])
    }
    source.onerror = () => {
      callbacks.onStatus('disconnected')
      // CONNECTING: the browser retries by itself. CLOSED: an HTTP error, so reopen from the last event.
      if (source?.readyState === EventSource.CLOSED) {
        source.close()
        retryLater(openStream)
      }
    }
  }

  async function loadSnapshot() {
    try {
      const events = await fetchEvents(id, abort.signal)
      if (closed) return
      lastSequence = events.reduce((max, event) => Math.max(max, event.sequence), 0)
      callbacks.onEvents(events)
      openStream()
    } catch {
      if (closed) return
      callbacks.onStatus('disconnected')
      retryLater(loadSnapshot)
    }
  }

  callbacks.onStatus('loading')
  void loadSnapshot()

  return () => {
    closed = true
    abort.abort()
    source?.close()
    clearTimeout(timer)
  }
}
