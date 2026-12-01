-- Run this once in Supabase: SQL Editor > New query > paste > Run.
create table if not exists kv (
  key text primary key,
  value text not null,
  updated_at timestamptz not null default now()
);
-- Lock the table down: with no policies, only your SECRET key can read or write it.
alter table kv enable row level security;
