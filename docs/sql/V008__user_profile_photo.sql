BEGIN;

ALTER TABLE public.users
    ADD COLUMN photo_filename VARCHAR(255) NULL;

COMMIT;
