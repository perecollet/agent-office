<script lang="ts">
  import { fetchSessions, type Session, type SessionEvent } from './lib/api'
  import EventList from './lib/EventList.svelte'
  import { watchSession, type ConnectionStatus } from './lib/sessionEvents'

  const REFRESH_MS = 10_000

  let sessions = $state.raw<Session[]>([])
  let sessionsLoaded = $state(false)
  let sessionsFailed = $state(false)
  let selectedId = $state<string | null>(null)
  let events = $state.raw<SessionEvent[]>([])
  let status = $state<ConnectionStatus>('loading')

  const startFormat = new Intl.DateTimeFormat('en-GB', {
    dateStyle: 'medium',
    timeStyle: 'short',
    hourCycle: 'h23',
  })

  const disconnected = $derived(sessionsFailed || status === 'disconnected')

  function label(session: Session): string {
    const ended = session.state === 'ENDED' ? ' (ended)' : ''
    return `${session.project} - ${startFormat.format(Date.parse(session.started_at))}${ended}`
  }

  // The next request is scheduled when the previous one finishes, so none overlap.
  $effect(() => {
    const abort = new AbortController()
    let timer: ReturnType<typeof setTimeout> | undefined

    async function refresh() {
      try {
        sessions = await fetchSessions(abort.signal)
        sessionsLoaded = true
        sessionsFailed = false
        // Only the first load picks a session; later ones must not change what is being viewed.
        if (selectedId === null && sessions.length > 0) selectedId = sessions[0].id
      } catch {
        if (abort.signal.aborted) return
        sessionsFailed = true
      }
      timer = setTimeout(refresh, REFRESH_MS)
    }

    void refresh()
    return () => {
      abort.abort()
      clearTimeout(timer)
    }
  })

  // Depends only on selectedId, so refreshing the sessions does not reopen the stream.
  $effect(() => {
    const id = selectedId
    if (id === null) return
    const stop = watchSession(id, {
      onEvents: (batch) => (events = [...events, ...batch]),
      onStatus: (next) => (status = next),
    })
    return () => {
      stop()
      events = []
    }
  })
</script>

<main>
  <h1>agent-office</h1>

  {#if sessions.length > 0}
    <label>
      Session
      <select bind:value={selectedId}>
        {#each sessions as session (session.id)}
          <option value={session.id}>{label(session)}</option>
        {/each}
      </select>
    </label>
  {/if}

  {#if disconnected}
    <p class="notice" role="status">Disconnected. Trying to reconnect...</p>
  {:else if !sessionsLoaded}
    <p role="status">Loading...</p>
  {:else if sessions.length === 0}
    <p role="status">No sessions yet</p>
  {:else if status === 'loading'}
    <p role="status">Loading events...</p>
  {/if}

  {#if selectedId !== null}
    <EventList {events} />
  {/if}
</main>
