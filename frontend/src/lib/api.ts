export interface Session {
  id: string
  project: string
  state: 'ACTIVE' | 'ENDED'
  started_at: string
  ended_at: string | null
}

export interface ToolInfo {
  name: string
  use_id: string | null
  path: string | null
  command: string | null
  description: string | null
  subagent_type: string | null
  duration_ms: number | null
  interrupted: boolean | null
}

export interface SessionEvent {
  sequence: number
  event_id: string
  type: string
  occurred_at: string
  agent_id: string | null
  agent_type: string | null
  tool: ToolInfo | null
  source: string | null
  model: string | null
  reason: string | null
  trigger: string | null
  notification_type: string | null
}

async function getJson<T>(url: string, signal?: AbortSignal): Promise<T> {
  const response = await fetch(url, { signal })
  if (!response.ok) {
    throw new Error(`GET ${url} failed with status ${response.status}`)
  }
  return response.json() as Promise<T>
}

export function fetchSessions(signal?: AbortSignal): Promise<Session[]> {
  return getJson('/api/sessions', signal)
}

export function fetchEvents(id: string, signal?: AbortSignal): Promise<SessionEvent[]> {
  return getJson(`/api/sessions/${encodeURIComponent(id)}/events`, signal)
}

export function streamUrl(id: string, after: number): string {
  return `/api/sessions/${encodeURIComponent(id)}/stream?after=${after}`
}
