-- Core tables shared by every BAGSGRAPHICS system: users, roles, auth tokens, audit, notifications, files, AI log.

create table roles (
    id          uuid primary key,
    name        varchar(50)  not null unique,
    description varchar(255),
    system      boolean      not null default false,
    created_at  timestamp(6) with time zone not null,
    updated_at  timestamp(6) with time zone not null
);

create table role_permissions (
    role_id    uuid        not null references roles (id) on delete cascade,
    permission varchar(80) not null,
    primary key (role_id, permission)
);

create table users (
    id            uuid primary key,
    email         varchar(254) not null unique,
    full_name     varchar(120) not null,
    password_hash varchar(100) not null,
    enabled       boolean      not null default true,
    last_login_at timestamp(6) with time zone,
    created_at    timestamp(6) with time zone not null,
    updated_at    timestamp(6) with time zone not null
);

create table user_roles (
    user_id uuid not null references users (id) on delete cascade,
    role_id uuid not null references roles (id),
    primary key (user_id, role_id)
);

create table refresh_tokens (
    id          uuid primary key,
    user_id     uuid        not null references users (id) on delete cascade,
    family_id   uuid        not null,
    token_hash  varchar(64) not null unique,
    expires_at  timestamp(6) with time zone not null,
    revoked_at  timestamp(6) with time zone,
    replaced_by uuid,
    ip          varchar(64),
    user_agent  varchar(255),
    created_at  timestamp(6) with time zone not null,
    updated_at  timestamp(6) with time zone not null
);
create index refresh_tokens_family_idx on refresh_tokens (family_id);
create index refresh_tokens_user_idx on refresh_tokens (user_id);
create index refresh_tokens_expires_idx on refresh_tokens (expires_at);

create table password_reset_tokens (
    id         uuid primary key,
    user_id    uuid        not null references users (id) on delete cascade,
    token_hash varchar(64) not null unique,
    expires_at timestamp(6) with time zone not null,
    used_at    timestamp(6) with time zone,
    created_at timestamp(6) with time zone not null,
    updated_at timestamp(6) with time zone not null
);
create index password_reset_tokens_user_idx on password_reset_tokens (user_id);

create table audit_events (
    id          uuid primary key,
    created_at  timestamp(6) with time zone not null,
    actor_id    uuid,
    actor_email varchar(254),
    action      varchar(60) not null,
    target_type varchar(60),
    target_id   varchar(64),
    details     text,
    ip          varchar(64)
);
create index audit_events_created_idx on audit_events (created_at desc);
create index audit_events_action_idx on audit_events (action);

create function audit_events_append_only() returns trigger as $$
begin
    raise exception 'audit_events is append-only';
end;
$$ language plpgsql;

create trigger audit_events_no_change
    before update or delete on audit_events
    for each row execute function audit_events_append_only();

create table notifications (
    id         uuid primary key,
    user_id    uuid         not null references users (id) on delete cascade,
    title      varchar(160) not null,
    body       text,
    link       varchar(500),
    read_at    timestamp(6) with time zone,
    created_at timestamp(6) with time zone not null,
    updated_at timestamp(6) with time zone not null
);
create index notifications_user_created_idx on notifications (user_id, created_at desc);
create index notifications_unread_idx on notifications (user_id) where read_at is null;

create table files (
    id            uuid primary key,
    owner_id      uuid         not null references users (id),
    original_name varchar(160) not null,
    content_type  varchar(120) not null,
    size_bytes    bigint       not null,
    sha256        varchar(64)  not null,
    storage_key   varchar(200) not null unique,
    created_at    timestamp(6) with time zone not null,
    updated_at    timestamp(6) with time zone not null
);
create index files_owner_idx on files (owner_id);

create table ai_suggestions (
    id            uuid primary key,
    task          varchar(80) not null,
    user_id       uuid,
    provider      varchar(20) not null,
    model         varchar(60),
    fallback      boolean     not null,
    input_chars   integer     not null,
    input_excerpt text,
    output        text,
    latency_ms    integer     not null,
    error         varchar(500),
    created_at    timestamp(6) with time zone not null,
    updated_at    timestamp(6) with time zone not null
);
create index ai_suggestions_created_idx on ai_suggestions (created_at desc);

-- System roles. ADMIN gets every permission in Permissions.ALL; a new system adds its own in V2+.
insert into roles (id, name, description, system, created_at, updated_at) values
    (gen_random_uuid(), 'ADMIN', 'Full access to the system', true, now(), now()),
    (gen_random_uuid(), 'USER', 'Signed-in user with no admin access', true, now(), now());

insert into role_permissions (role_id, permission)
select r.id, p.permission
from roles r
cross join (values ('users:read'), ('users:write'), ('roles:read'), ('roles:write'),
                   ('audit:read'), ('files:manage-all'), ('ai:read')) as p(permission)
where r.name = 'ADMIN';
