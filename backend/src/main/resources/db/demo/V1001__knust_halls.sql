-- DEMO ONLY (classpath:db/demo). The six real KNUST traditional halls of residence (names from knust.edu.gh;
-- all six have been mixed halls since 2018/19). The two invented demo halls are renamed in place so their rooms and
-- tickets carry over. Blocks and room numbers below are still placeholders until the hall offices supply real lists.
update hostels set name = 'Unity Hall', area = 'Traditional hall of residence, KNUST Kumasi', updated_at = now()
where id = 'a0000000-0000-0000-0000-000000000001';
update hostels set name = 'Queen Elizabeth II Hall', area = 'Traditional hall of residence, KNUST Kumasi', updated_at = now()
where id = 'a0000000-0000-0000-0000-000000000002';

insert into hostels (id, name, area, created_at, updated_at) values
    ('a0000000-0000-0000-0000-000000000003', 'University Hall', 'Traditional hall of residence, KNUST Kumasi', now(), now()),
    ('a0000000-0000-0000-0000-000000000004', 'Republic Hall', 'Traditional hall of residence, KNUST Kumasi', now(), now()),
    ('a0000000-0000-0000-0000-000000000005', 'Independence Hall', 'Traditional hall of residence, KNUST Kumasi', now(), now()),
    ('a0000000-0000-0000-0000-000000000006', 'Africa Hall', 'Traditional hall of residence, KNUST Kumasi', now(), now())
on conflict do nothing;

insert into rooms (id, hostel_id, block, room_no, capacity, created_at, updated_at)
select gen_random_uuid(), h.id, b.block, b.block || lpad(n::text, 2, '0'), 4, now(), now()
from hostels h
cross join (values ('A'), ('B'), ('C')) as b(block)
cross join generate_series(1, 12) as n
where h.id in ('a0000000-0000-0000-0000-000000000003', 'a0000000-0000-0000-0000-000000000004',
               'a0000000-0000-0000-0000-000000000005', 'a0000000-0000-0000-0000-000000000006');
