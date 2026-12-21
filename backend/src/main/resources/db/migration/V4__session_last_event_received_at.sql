-- When the server received the last new event of the session. It is not occurred_at, which comes from the clock
-- of the laptop. A session that gets no event for a while is idle, and stops being listed.
alter table sessions add column last_event_received_at timestamptz;

-- The reception time of old events was not stored: the latest occurred_at is the closest approximation.
update sessions s
set last_event_received_at = coalesce((select max(e.occurred_at) from events e where e.session_id = s.id), s.started_at);

alter table sessions alter column last_event_received_at set not null;
