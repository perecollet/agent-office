-- The users that own the data. A user is recognised by the GitHub id, because the login can change.
-- login is not unique: GitHub lets someone else take a name that was released.
create table users (
    id        uuid primary key,
    github_id bigint unique,
    login     text,
    check ((github_id is null) = (login is null))
);

-- The owner of everything recorded so far. Nobody has claimed it yet: the first login takes it.
-- Without this row, events would fail before that login.
insert into users (id) values ('7d0c3f0e-5f0b-4b8e-9c53-3a1f6f2f9b10');

alter table projects add foreign key (owner_id) references users (id);
