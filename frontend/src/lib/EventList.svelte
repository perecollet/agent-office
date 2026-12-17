<script lang="ts">
  import type { SessionEvent } from './api'

  let { events }: { events: SessionEvent[] } = $props()

  // Newest first. `sequence` is the arrival order, so it only breaks ties; late events land in place.
  const sorted = $derived(
    events.toSorted(
      (a, b) =>
        Date.parse(b.occurred_at) - Date.parse(a.occurred_at) || b.sequence - a.sequence,
    ),
  )

  const timeFormat = new Intl.DateTimeFormat('en-GB', { timeStyle: 'medium', hourCycle: 'h23' })
  const dateTimeFormat = new Intl.DateTimeFormat('en-GB', {
    dateStyle: 'medium',
    timeStyle: 'medium',
    hourCycle: 'h23',
  })

  function summary(event: SessionEvent): string {
    const tool = event.tool
    if (tool) {
      const detail = [tool.subagent_type, tool.description].filter(Boolean).join(': ')
      return tool.path || tool.command || detail
    }
    return (
      event.notification_type ||
      event.reason ||
      event.trigger ||
      event.source ||
      event.agent_type ||
      ''
    )
  }
</script>

<table>
  <thead>
    <tr><th>Time</th><th>Event</th><th>Tool</th><th>Summary</th></tr>
  </thead>
  <tbody>
    {#each sorted as event (event.sequence)}
      {@const text = summary(event)}
      <tr class:failure={event.type === 'PostToolUseFailure'}>
        <td>
          <time datetime={event.occurred_at} title={dateTimeFormat.format(Date.parse(event.occurred_at))}>
            {timeFormat.format(Date.parse(event.occurred_at))}
          </time>
        </td>
        <td>{event.type}</td>
        <td>{event.tool?.name ?? ''}</td>
        <td class="summary" title={text}>{text}</td>
      </tr>
    {/each}
  </tbody>
</table>
