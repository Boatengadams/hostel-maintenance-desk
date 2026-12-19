-- BAGS, 19 Dec 2026: images removed. Reports are text and fault picks only; the fault list shows icons.
-- ticket_photos and files stay for now so the nightly job can delete photos already stored (database and disk).
alter table fault_types drop column photo_file_id, drop column photo_path, drop column photo_credit;
