-- DEMO ONLY. Hall colours: University Hall (Katanga) yellow and black, as BAGS gave them; Unity Hall (Conti) wine and
-- Queen Elizabeth II Hall (Queens) blue, from public write-ups, still to confirm with the halls. Africa, Republic and
-- Independence Halls stay unset (sources disagree or are silent) and use the default theme until confirmed.
update hostels set color_primary = '#f5c400', color_secondary = '#111111' where id = 'a0000000-0000-0000-0000-000000000003';
update hostels set color_primary = '#7b1e3a', color_secondary = null where id = 'a0000000-0000-0000-0000-000000000001';
update hostels set color_primary = '#1f4fbf', color_secondary = null where id = 'a0000000-0000-0000-0000-000000000002';
