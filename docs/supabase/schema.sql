-- ==================== Supabase schema for Knights of Bali ====================
-- Run this once in the Supabase SQL Editor (docs/supabase/setup.md, step 3).
--
-- Column names map 1:1 to the pipe-delimited fields in data/*.txt so the
-- Java SyncManager can translate rows without a mapping layer:
--   users.txt:   ROLE|UserId|Name|Points|PasswordSalt|PasswordHash
--   spots.txt:   BIN|SpotID|Area|Desc|Bins|NONE|lat|lng
--                DIRTY|SpotID|Area|Desc|ReporterID|Status|Photo|lat|lng
--   events.txt:  EventID|Title|Category|Date|MaxCap|Count|P1,P2|lat|lng
--   logs.txt:    LogID|UserID|EventID|TrashType|WeightKg|PointsEarned
--
-- Every table carries updated_at + machine_id for offline sync:
--   last-write-wins by updated_at, and CLEANED spot status is sticky.
-- No foreign keys: journal entries can arrive out of referential order
-- (a trash log may sync before the event it belongs to).

create table if not exists users (
    user_id       text primary key,
    role          text not null,            -- LOCAL | TOURIST | ORGANIZER | GOV
    name          text not null,
    points        integer not null default 0,
    password_salt text not null default '',
    password_hash text not null default '',
    updated_at    timestamptz not null default now(),
    machine_id    text not null default ''
);

create table if not exists spots (
    spot_id        text primary key,
    spot_type      text not null,           -- BIN | DIRTY
    area           text not null default '',
    description    text not null default '',
    bin_categories text not null default '',-- BIN only ('' for DIRTY)
    reporter_id    text not null default '',-- DIRTY only ('' for BIN)
    status         text not null default '',-- DIRTY only: PENDING | CLEANED
    photo_name     text not null default '',-- file name in data/photos/
    lat            double precision not null default 0,
    lng            double precision not null default 0,
    updated_at     timestamptz not null default now(),
    machine_id     text not null default ''
);

create table if not exists events (
    event_id      text primary key,
    title         text not null,
    category      text not null default '',
    event_date    text not null default '', -- ISO date string, e.g. 2026-12-04
    max_capacity  integer not null default 1,
    participants  text not null default 'NONE', -- CSV of user ids or NONE
    lat           double precision not null default 0,
    lng           double precision not null default 0,
    updated_at    timestamptz not null default now(),
    machine_id    text not null default ''
);

create table if not exists trash_logs (
    log_id        text primary key,
    user_id       text not null,
    event_id      text not null default '',
    trash_type    text not null default '',
    weight_kg     double precision not null default 0,
    points_earned integer not null default 0,
    updated_at    timestamptz not null default now(),
    machine_id    text not null default ''
);

-- Storage bucket for evidence photos (created via SQL for one-shot setup;
-- public read so the web map can render pins' photos without a signed URL).
insert into storage.buckets (id, name, public)
values ('photos', 'photos', true)
on conflict (id) do nothing;
