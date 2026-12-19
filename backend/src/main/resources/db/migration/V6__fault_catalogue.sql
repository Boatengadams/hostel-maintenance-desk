-- Fault catalogue (BAGS, 19 Dec 2026): students pick a fault (or several) instead of describing it from scratch.
-- Each fault sets the trade and usual urgency at once; the AI only reads the student's extra words and photos to raise
-- the urgency (never lower it) and to write the safety tip. Admins edit this list in the app (Hostels & trades → Faults).
create table fault_types (
    id               uuid primary key,
    name             varchar(80)  not null unique,
    category_id      uuid         not null references categories (id),
    default_priority varchar(10)  not null check (default_priority in ('LOW', 'MEDIUM', 'HIGH', 'EMERGENCY')),
    keywords         varchar(500) not null default '',
    icon             varchar(30)  not null default 'tool',
    photo_file_id    uuid references files (id),
    photo_path       varchar(200),
    photo_credit     varchar(300),
    sort_order       integer      not null default 100,
    active           boolean      not null default true,
    created_at       timestamp(6) with time zone not null,
    updated_at       timestamp(6) with time zone not null
);

alter table tickets add column fault_type_id uuid references fault_types (id);
-- "Same fault nearby?" (open tickets of one fault in one hostel block) and "common in your hall" counts.
create index tickets_fault_idx on tickets (fault_type_id, created_at) where fault_type_id is not null;

-- A student with the same fault (e.g. no water in Block A) adds "me too" instead of a duplicate report.
create table ticket_me_too (
    ticket_id  uuid not null references tickets (id) on delete cascade,
    user_id    uuid not null references users (id),
    created_at timestamp(6) with time zone not null,
    primary key (ticket_id, user_id)
);

-- Triage source FAULT: trade and urgency came from the picked fault (possibly raised by the AI or keywords).
alter table triage drop constraint triage_source_check;
alter table triage add constraint triage_source_check check (source in ('AI', 'KEYWORDS', 'MANUAL', 'FAULT'));

insert into fault_types (id, name, category_id, default_priority, icon, keywords, sort_order, created_at, updated_at)
select gen_random_uuid(), f.name, c.id, f.priority, f.icon, f.keywords, f.sort_order, now(), now()
from (values
    ('Sparks or burning smell from a socket', 'Electrical', 'EMERGENCY', 'fire', 'sparks,spark,burning,burnt,smoke,smoking,melting,socket burning,fire', 10),
    ('Exposed or hanging wires', 'Electrical', 'EMERGENCY', 'lightning', 'naked wire,exposed wire,live wire,hanging wire,open wire,wires out', 20),
    ('Electric shock from a switch or socket', 'Electrical', 'EMERGENCY', 'lightning', 'shock,shocked,current shock,electrocuted,tingling', 30),
    ('No power in the room', 'Electrical', 'HIGH', 'lightningSlash', 'no current,no light,light off,lights out,power off,dumsor,blackout,no electricity,off', 40),
    ('Prepaid meter problem', 'Electrical', 'HIGH', 'lightning', 'meter,prepaid,units,credit,meter beeping,meter off,token', 50),
    ('Socket not working', 'Electrical', 'MEDIUM', 'plug', 'dead socket,socket not working,charger not charging,plug,no current in socket', 60),
    ('Loose or broken socket or switch', 'Electrical', 'MEDIUM', 'plugs', 'loose socket,broken switch,cracked socket,switch faulty,switch loose,socket falling', 70),
    ('Bulb or tube light not working', 'Electrical', 'MEDIUM', 'lightbulb', 'bulb,light bulb,tube,fluorescent,light not on,blown bulb,bulb dead', 80),
    ('Light keeps flickering', 'Electrical', 'MEDIUM', 'lightbulb', 'flicker,flickering,blinking,blinking light,light going off and on', 90),
    ('Burst pipe or flooding', 'Plumbing', 'EMERGENCY', 'waves', 'burst pipe,flooding,flood,water everywhere,gushing,pipe burst', 100),
    ('No water in the taps', 'Plumbing', 'HIGH', 'dropSlash', 'no water,water not flowing,dry tap,water off,taps dry,no flow', 110),
    ('Toilet blocked or overflowing', 'Plumbing', 'HIGH', 'toilet', 'blocked toilet,choked,choked toilet,overflowing toilet,toilet overflow,toilet full', 120),
    ('Toilet won''t flush', 'Plumbing', 'HIGH', 'toilet', 'flush,flushing,cistern,flusher,handle,toilet not flushing,cistern empty', 130),
    ('Leaking or dripping tap', 'Plumbing', 'MEDIUM', 'drop', 'dripping tap,tap leaking,tap won''t close,tap drip,tap broken,tap loose', 140),
    ('Leaking pipe under sink or in wall', 'Plumbing', 'MEDIUM', 'pipe', 'pipe leak,leaking pipe,wet wall,water under sink,pipe dripping', 150),
    ('Shower not working', 'Plumbing', 'MEDIUM', 'shower', 'shower head,shower,no water in shower,shower leaking,shower broken', 160),
    ('Blocked sink or drain', 'Plumbing', 'MEDIUM', 'pipe', 'drain,sink blocked,choked drain,drain smell,water not going,gutter,bathroom drain', 170),
    ('Broken toilet seat', 'Plumbing', 'LOW', 'toilet', 'toilet seat,seat broken,seat cover,toilet lid', 180),
    ('Door won''t lock', 'Carpentry', 'HIGH', 'lock', 'lock,padlock,can''t lock,cannot lock,latch,door lock broken,lock spoilt', 190),
    ('Key stuck, broken or lost', 'Carpentry', 'HIGH', 'key', 'key stuck,key broke,key broken,lost key,key won''t turn,key missing', 200),
    ('Door broken or off its hinges', 'Carpentry', 'HIGH', 'door', 'hinge,door broken,door won''t close,door off,door falling,door stuck', 210),
    ('Window or louvre won''t close', 'Carpentry', 'HIGH', 'wind', 'window,louvre,louvres,louver,window won''t close,window latch,window lock', 220),
    ('Broken window glass or louvre blades', 'Carpentry', 'HIGH', 'warning', 'broken glass,louvre blade,louvre blades,cracked glass,shattered,glass broken', 230),
    ('Door handle broken', 'Carpentry', 'MEDIUM', 'doorOpen', 'handle,knob,door handle,handle loose', 240),
    ('Broken bed or bed slats', 'Carpentry', 'MEDIUM', 'bed', 'bed,slat,slats,bunk,bed frame,bed broken,mattress support', 250),
    ('Wardrobe or locker door broken', 'Carpentry', 'MEDIUM', 'door', 'wardrobe,locker,cupboard,cabinet,closet', 260),
    ('Torn mosquito net or window net', 'Carpentry', 'MEDIUM', 'bug', 'net,mosquito net,mesh,window net,screen,netting', 270),
    ('Broken study table or chair', 'Carpentry', 'LOW', 'chair', 'table,desk,chair,stool,study table,reading table', 280),
    ('Ceiling leaking when it rains', 'Masonry', 'HIGH', 'cloudRain', 'roof leak,ceiling leak,rain,dripping ceiling,roof leaking,water from ceiling', 290),
    ('Ceiling board sagging or falling', 'Masonry', 'HIGH', 'warning', 'ceiling falling,sagging ceiling,ceiling board,ceiling coming down,pop ceiling', 300),
    ('Crack in wall or ceiling', 'Masonry', 'MEDIUM', 'wall', 'crack,cracked wall,wall crack,ceiling crack', 310),
    ('Broken floor tiles', 'Masonry', 'LOW', 'wall', 'tile,floor tile,broken tile,tiles,floor broken', 320),
    ('Peeling paint or damp wall', 'Masonry', 'LOW', 'wall', 'paint,peeling,damp,mould,mold,wet patch,fungus', 330),
    ('Ceiling fan wobbling or noisy', 'Appliances', 'HIGH', 'fan', 'fan shaking,wobbling,fan noise,fan noisy,fan falling,fan loose', 340),
    ('Ceiling fan not working', 'Appliances', 'MEDIUM', 'fan', 'fan,ceiling fan,fan not spinning,fan dead,regulator,fan slow', 350),
    ('Water heater not working', 'Appliances', 'MEDIUM', 'thermometer', 'water heater,heater,hot water,geyser,no hot water', 360),
    ('Air conditioner not working', 'Appliances', 'MEDIUM', 'snowflake', 'ac,a/c,air condition,air conditioner,aircon,ac leaking,ac not cooling', 370),
    ('Bedbugs', 'Pest control', 'MEDIUM', 'bug', 'bedbugs,bed bugs,bites,bugs in bed,bug bites', 380),
    ('Rats or mice', 'Pest control', 'MEDIUM', 'bug', 'rat,rats,mice,mouse,rodent,rodents', 390),
    ('Termites eating wood', 'Pest control', 'MEDIUM', 'bugBeetle', 'termites,white ants,wood dust,termite', 400),
    ('Cockroaches or ants', 'Pest control', 'LOW', 'bugBeetle', 'cockroach,cockroaches,ants,insects,roaches', 410),
    ('Bad smell in room or bathroom', 'General', 'MEDIUM', 'wind', 'smell,odour,odor,stench,smelling,bad smell', 420),
    ('Rubble or mess left after a repair', 'General', 'LOW', 'broom', 'debris,cleaning,dust,rubble,mess,left behind', 430)
) as f(name, trade, priority, icon, keywords, sort_order)
join categories c on c.name = f.trade;
