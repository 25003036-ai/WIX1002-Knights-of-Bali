-- ==================== Subak migration (run ONCE) ====================
-- Adds the columns the Subak web app needs so these also sync between
-- users: profile pictures, and each event's reward points, organizer and
-- completed status.
--
-- How: Supabase dashboard -> SQL Editor -> New query -> paste this whole
-- file -> Run. Expected: "Success. No rows returned". Safe to run twice.
-- The running app notices the new columns within a few seconds; no
-- restart needed.
--
-- The columns are deliberately nullable with NO default: NULL means "not
-- sent yet" (rows written before this migration), so the app never
-- overwrites a local picture or event points with blanks. The app itself
-- always sends a value:
--   avatar_photo   stored photo name, or 'NONE' for no picture
--   reward_points  0..200 points paid to each volunteer on completion
--   organizer_id   user id of the organizer, or 'NONE'
--   status         'OPEN' or 'COMPLETED' (COMPLETED never goes back)

alter table public.users  add column if not exists avatar_photo  text;
alter table public.events add column if not exists reward_points integer;
alter table public.events add column if not exists organizer_id  text;
alter table public.events add column if not exists status        text;

-- Make the REST API see the new columns straight away.
notify pgrst, 'reload schema';
