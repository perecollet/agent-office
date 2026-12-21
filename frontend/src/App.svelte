<script lang="ts">
  import { fetchSessions, type Session, type SessionEvent } from './lib/api'
  import EventList from './lib/EventList.svelte'
  import { watchSession, type ConnectionStatus } from './lib/sessionEvents'

  const REFRESH_MS = 10_000

  let sessions = $state.raw<Session[]>([])
  let sessionsLoaded = $state(false)
  let sessionsFailed = $state(false)
  let selectedId = $state<string | null>(null)
  // Last known copy of the selected session, kept after it leaves the list (ended or idle).
  let viewed = $state.raw<Session | null>(null)
  let events = $state.raw<SessionEvent[]>([])
  let status = $state<ConnectionStatus>('loading')

  const startFormat = new Intl.DateTimeFormat('en-GB', {
    dateStyle: 'medium',
    timeStyle: 'short',
    hourCycle: 'h23',
  })

  const disconnected = $derived(sessionsFailed || status === 'disconnected')

  // The viewed session leaves the list when it ends or goes idle. Until the user picks another one it stays as the
  // first option, and comes back to normal if it returns to the list.
  const departed = $derived(
    viewed !== null && !sessions.some((session) => session.id === viewed?.id) ? viewed : null,
  )
  const options = $derived(departed === null ? sessions : [departed, ...sessions])
  const departedReason = $derived(hasEnded(events) ? 'ended' : 'idle')

  // Mirrors the domain rule (a SessionEnd later than every SessionStart) with the events the page already has,
  // to avoid a new endpoint.
  function hasEnded(list: SessionEvent[]): boolean {
    const latest = (type: string) =>
      Math.max(-Infinity, ...list.filter((e) => e.type === type).map((e) => Date.parse(e.occurred_at)))
    const end = latest('SessionEnd')
    // A SessionStart at the same time as the SessionEnd does not reopen the session.
    return end !== -Infinity && end >= latest('SessionStart')
  }

  function label(session: Session): string {
    const reason = session.id === departed?.id ? ` (${departedReason})` : ''
    return `${session.project} - ${startFormat.format(Date.parse(session.started_at))}${reason}`
  }

  function select(id: string) {
    selectedId = id
    // Picking the departed session finds nothing in the list, so viewed keeps the old copy.
    viewed = sessions.find((session) => session.id === id) ?? viewed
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
        viewed = sessions.find((session) => session.id === selectedId) ?? viewed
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

  {#if options.length > 0}
    <label>
      Session
      <select value={selectedId} onchange={(e) => select(e.currentTarget.value)}>
        {#each options as session (session.id)}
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
    <p role="status">No active sessions</p>
  {/if}

  {#if !disconnected && sessionsLoaded && selectedId !== null && status === 'loading'}
    <p role="status">Loading events...</p>
  {/if}

  {#if selectedId !== null}
    <EventList {events} />
  {/if}
</main>
