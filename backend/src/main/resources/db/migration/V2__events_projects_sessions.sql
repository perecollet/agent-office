-- owner_id has no foreign key yet: the users table arrives in milestone 2.
create table projects (
    id       bigint generated always as identity primary key,
    owner_id uuid not null,
    name     text not null,
    unique (owner_id, name),
    unique (id, owner_id) -- target of the foreign key of sessions
);

create table sessions (
    id                bigint generated always as identity primary key,
    project_id        bigint      not null,
    owner_id          uuid        not null, -- repeated from the project, to make the session unique per owner
    claude_session_id text        not null,
    state             text        not null check (state in ('ACTIVE', 'ENDED')),
    started_at        timestamptz not null,
    ended_at          timestamptz,
    unique (owner_id, claude_session_id),
    foreign key (project_id, owner_id) references projects (id, owner_id)
);

create table events (
    sequence    bigint generated always as identity primary key, -- arrival order
    session_id  bigint      not null references sessions (id),
    event_id    uuid        not null, -- given by the hook
    type        text        not null,
    occurred_at timestamptz not null,
    payload     jsonb       not null, -- already truncated
    unique (session_id, event_id)
);

create index on events (session_id, occurred_at, sequence);
