-- DEMO ONLY (loaded when FLYWAY_LOCATIONS includes classpath:db/demo). Invented places, no personal data.
insert into hostels (id, name, area, created_at, updated_at) values
    ('a0000000-0000-0000-0000-000000000001', 'Asante Hall', 'North campus', now(), now()),
    ('a0000000-0000-0000-0000-000000000002', 'Volta Hostel', 'South campus', now(), now());

insert into rooms (id, hostel_id, block, room_no, capacity, created_at, updated_at)
select gen_random_uuid(), h.id, b.block, b.block || lpad(n::text, 2, '0'), 4, now(), now()
from hostels h
cross join (values ('A'), ('B'), ('C')) as b(block)
cross join generate_series(1, 12) as n
where h.id in ('a0000000-0000-0000-0000-000000000001', 'a0000000-0000-0000-0000-000000000002');
