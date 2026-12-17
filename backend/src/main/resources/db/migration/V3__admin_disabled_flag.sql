-- An account an admin disabled must never be re-enabled by a sign-up link.
alter table users add column disabled_by_admin boolean not null default false;
