-- A manager may confirm before any suggestion exists (e.g. AI still running): record that as MANUAL.
alter table triage drop constraint triage_source_check;
alter table triage add constraint triage_source_check check (source in ('AI', 'KEYWORDS', 'MANUAL'));
