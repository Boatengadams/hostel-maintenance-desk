-- Hostel Maintenance Desk: places, people, tickets, triage, bookings.
-- See docs/03-system-design.md §3 for the data model and the rules these constraints enforce.

create extension if not exists btree_gist;

-- ---------- campus ----------
create table hostels (
    id         uuid primary key,
    name       varchar(80)  not null unique,
    area       varchar(120),
    active     boolean      not null default true,
    created_at timestamp(6) with time zone not null,
    updated_at timestamp(6) with time zone not null
);

create table rooms (
    id         uuid primary key,
    hostel_id  uuid        not null references hostels (id),
    block      varchar(20) not null,
    room_no    varchar(20) not null,
    capacity   integer     not null default 1 check (capacity between 1 and 20),
    active     boolean     not null default true,
    created_at timestamp(6) with time zone not null,
    updated_at timestamp(6) with time zone not null,
    unique (hostel_id, block, room_no)
);
create index rooms_hostel_idx on rooms (hostel_id);

create table categories (
    id         uuid primary key,
    name       varchar(60)  not null unique,
    keywords   text         not null default '',   -- comma-separated, lower case
    active     boolean      not null default true,
    sort_order integer      not null default 100,
    created_at timestamp(6) with time zone not null,
    updated_at timestamp(6) with time zone not null
);

-- R4: overdue time per priority, plus keywords the fallback classifier uses for priority.
create table priority_sla (
    priority varchar(10) primary key check (priority in ('LOW', 'MEDIUM', 'HIGH', 'EMERGENCY')),
    hours    integer     not null check (hours > 0),
    keywords text        not null default ''
);

-- ---------- people ----------
create table residents (
    user_id            uuid primary key references users (id) on delete cascade,
    room_id            uuid        not null references rooms (id),
    phone              varchar(20) not null,
    notice_accepted_at timestamp(6) with time zone not null,
    created_at         timestamp(6) with time zone not null,
    updated_at         timestamp(6) with time zone not null
);
create index residents_room_idx on residents (room_id);

create table artisans (
    user_id    uuid primary key references users (id) on delete cascade,
    phone      varchar(20) not null,
    active     boolean     not null default true,
    created_at timestamp(6) with time zone not null,
    updated_at timestamp(6) with time zone not null
);

create table artisan_categories (
    artisan_id  uuid not null references artisans (user_id) on delete cascade,
    category_id uuid not null references categories (id),
    primary key (artisan_id, category_id)
);

create table hostel_managers (
    user_id   uuid not null references users (id) on delete cascade,
    hostel_id uuid not null references hostels (id) on delete cascade,
    primary key (user_id, hostel_id)
);
create index hostel_managers_hostel_idx on hostel_managers (hostel_id);

-- D1: student sign-up is confirmed by a link sent to the KNUST email address.
create table email_verifications (
    id         uuid primary key,
    user_id    uuid        not null references users (id) on delete cascade,
    token_hash varchar(64) not null unique,
    expires_at timestamp(6) with time zone not null,
    used_at    timestamp(6) with time zone,
    created_at timestamp(6) with time zone not null,
    updated_at timestamp(6) with time zone not null
);
create index email_verifications_user_idx on email_verifications (user_id);

-- ---------- tickets ----------
create sequence ticket_number_seq start 1;

create table tickets (
    id                uuid primary key,
    number            bigint       not null unique default nextval('ticket_number_seq'),
    reporter_id       uuid         not null references users (id),
    room_id           uuid         not null references rooms (id),
    description       varchar(1000) not null,
    spot              varchar(120) not null,
    preferred_windows jsonb        not null default '[]'::jsonb,
    status            varchar(20)  not null default 'OPEN'
        check (status in ('OPEN', 'BOOKED', 'ON_THE_WAY', 'IN_PROGRESS', 'FIXED', 'CLOSED', 'CANCELLED')),
    category_id       uuid references categories (id),
    priority          varchar(10) check (priority in ('LOW', 'MEDIUM', 'HIGH', 'EMERGENCY')),
    triage_confirmed  boolean      not null default false,
    due_at            timestamp(6) with time zone,
    fixed_at          timestamp(6) with time zone,
    closed_at         timestamp(6) with time zone,
    rating            smallint check (rating between 1 and 5),
    rating_comment    varchar(500),
    created_at        timestamp(6) with time zone not null,
    updated_at        timestamp(6) with time zone not null,
    check (rating is null or status = 'CLOSED')
);
create index tickets_queue_idx on tickets (status, priority, created_at);
create index tickets_reporter_idx on tickets (reporter_id, created_at desc);
create index tickets_room_idx on tickets (room_id, created_at);
create index tickets_due_idx on tickets (due_at) where status not in ('FIXED', 'CLOSED', 'CANCELLED');
create index tickets_fixed_idx on tickets (fixed_at) where status = 'FIXED';

create table ticket_status_log (
    id          uuid primary key,
    ticket_id   uuid        not null references tickets (id),
    from_status varchar(20),
    to_status   varchar(20) not null,
    actor_id    uuid,
    note        varchar(500),
    at          timestamp(6) with time zone not null
);
create index ticket_status_log_ticket_idx on ticket_status_log (ticket_id, at);

create function append_only() returns trigger as $$
begin
    raise exception '% is append-only', tg_table_name;
end;
$$ language plpgsql;

create trigger ticket_status_log_no_change
    before update or delete on ticket_status_log
    for each row execute function append_only();

create table ticket_photos (
    ticket_id uuid    not null references tickets (id) on delete cascade,
    file_id   uuid    not null unique references files (id) on delete cascade,
    position  integer not null check (position between 1 and 3),
    primary key (ticket_id, position)
);

-- ---------- triage ----------
create table triage (
    ticket_id             uuid primary key references tickets (id) on delete cascade,
    source                varchar(10)  not null check (source in ('AI', 'KEYWORDS')),
    suggested_category_id uuid         not null references categories (id),
    suggested_priority    varchar(10)  not null check (suggested_priority in ('LOW', 'MEDIUM', 'HIGH', 'EMERGENCY')),
    confidence            numeric(3, 2) not null check (confidence between 0 and 1),
    reason                varchar(300),
    safety_tip            varchar(300),
    tools                 varchar(300),
    final_category_id     uuid references categories (id),
    final_priority        varchar(10) check (final_priority in ('LOW', 'MEDIUM', 'HIGH', 'EMERGENCY')),
    confirmed_by          uuid references users (id),
    confirmed_at          timestamp(6) with time zone,
    created_at            timestamp(6) with time zone not null,
    updated_at            timestamp(6) with time zone not null
);

-- ---------- bookings ----------
create table bookings (
    id          uuid primary key,
    ticket_id   uuid        not null references tickets (id),
    artisan_id  uuid        not null references artisans (user_id),
    booked_by   uuid        not null references users (id),
    visit_start timestamp(6) with time zone not null,
    visit_end   timestamp(6) with time zone not null,
    visit       tstzrange generated always as (tstzrange(visit_start, visit_end, '[)')) stored,
    current     boolean     not null default true,
    end_reason  varchar(500),
    created_at  timestamp(6) with time zone not null,
    updated_at  timestamp(6) with time zone not null,
    check (visit_end > visit_start),
    -- R3: an artisan can't have two current visits that overlap, even if two managers book at the same moment.
    constraint bookings_no_double_booking exclude using gist (artisan_id with =, visit with &&) where (current)
);
create unique index bookings_one_current_per_ticket on bookings (ticket_id) where current;
create index bookings_ticket_idx on bookings (ticket_id);

-- ---------- roles and permissions ----------
insert into roles (id, name, description, system, created_at, updated_at) values
    (gen_random_uuid(), 'RESIDENT', 'Student living in a hostel: reports and tracks faults', true, now(), now()),
    (gen_random_uuid(), 'MANAGER', 'Hostel manager: reviews, books and monitors faults for their hostels', true, now(), now()),
    (gen_random_uuid(), 'ARTISAN', 'Tradesperson: sees and updates assigned jobs', true, now(), now());

insert into role_permissions (role_id, permission)
select r.id, p.permission
from roles r
cross join (values ('tickets:report')) as p(permission)
where r.name = 'RESIDENT';

insert into role_permissions (role_id, permission)
select r.id, p.permission
from roles r
cross join (values ('tickets:manage'), ('artisans:manage'), ('insights:read')) as p(permission)
where r.name = 'MANAGER';

insert into role_permissions (role_id, permission)
select r.id, p.permission
from roles r
cross join (values ('jobs:work')) as p(permission)
where r.name = 'ARTISAN';

insert into role_permissions (role_id, permission)
select r.id, p.permission
from roles r
cross join (values ('tickets:report'), ('tickets:manage'), ('artisans:manage'), ('insights:read'),
                   ('jobs:work'), ('catalog:manage')) as p(permission)
where r.name = 'ADMIN';

-- ---------- reference data (editable by admins) ----------
insert into priority_sla (priority, hours, keywords) values
    ('EMERGENCY', 4,   'spark,sparks,smoke,fire,burning,burnt smell,shock,electrocut,exposed wire,flood,flooding,gas,collapsed,ceiling fell'),
    ('HIGH',      24,  'no water,no power,no light,blackout,leaking,leak,blocked toilet,overflow,broken lock,cannot lock,won''t lock,broken door,broken window'),
    ('MEDIUM',    72,  'dripping,faulty,not working,broken,loose,crack,stuck,slow drain,flicker'),
    ('LOW',       168, '');

insert into categories (id, name, keywords, sort_order, created_at, updated_at) values
    (gen_random_uuid(), 'Electrical', 'socket,plug,spark,sparks,switch,bulb,light,lamp,wire,wiring,power,fuse,breaker,shock,meter,flicker', 10, now(), now()),
    (gen_random_uuid(), 'Plumbing', 'tap,pipe,leak,leaking,water,toilet,flush,sink,drain,shower,cistern,drip,overflow,blocked', 20, now(), now()),
    (gen_random_uuid(), 'Carpentry', 'door,lock,hinge,window,wardrobe,bed,table,chair,shelf,drawer,wood,handle,key', 30, now(), now()),
    (gen_random_uuid(), 'Masonry', 'wall,crack,ceiling,floor,tile,tiles,plaster,concrete,roof,step', 40, now(), now()),
    (gen_random_uuid(), 'Appliances', 'fan,ceiling fan,fridge,air condition,ac,heater,kettle,cooker,water heater', 50, now(), now()),
    (gen_random_uuid(), 'Pest control', 'cockroach,cockroaches,rat,rats,mice,bedbug,bedbugs,ants,mosquito,termite,termites', 60, now(), now()),
    (gen_random_uuid(), 'General', '', 999, now(), now());
