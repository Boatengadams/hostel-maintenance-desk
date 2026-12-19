-- Each hall's own colours (BAGS, 19 Dec 2026). Optional: a hall without colours uses the app's navy + coral.
-- Stored as lowercase #rrggbb; the app derives readable shades from them (it never puts text on a colour that fails AA).
alter table hostels
    add column color_primary   varchar(7) check (color_primary ~ '^#[0-9a-f]{6}$'),
    add column color_secondary varchar(7) check (color_secondary ~ '^#[0-9a-f]{6}$');
