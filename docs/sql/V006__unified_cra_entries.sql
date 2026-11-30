BEGIN;

ALTER TABLE public.activities
    ADD COLUMN type varchar(16) NOT NULL DEFAULT 'TRAVAIL',
    ADD CONSTRAINT ck_activities_type CHECK (type IN ('TRAVAIL', 'ABSENCE'));

INSERT INTO public.activities (name, active, type)
VALUES ('Congé payé', true, 'ABSENCE'),
       ('Congé maladie', true, 'ABSENCE'),
       ('Absence autorisée', true, 'ABSENCE');

ALTER TABLE public.cra_entries ALTER COLUMN project_id DROP NOT NULL;

CREATE UNIQUE INDEX uq_cra_entries_absence
    ON public.cra_entries (cra_id, work_date, activity_id)
    WHERE project_id IS NULL;

COMMIT;
