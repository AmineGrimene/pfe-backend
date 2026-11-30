BEGIN;

ALTER TABLE public.cra
    ADD COLUMN rejection_reason varchar(1000),
    ADD COLUMN validated_by bigint,
    ADD COLUMN validated_at timestamptz,
    ADD CONSTRAINT fk_cra_validator FOREIGN KEY (validated_by) REFERENCES public.users (id),
    ADD CONSTRAINT ck_cra_rejection_reason CHECK (
        (status = 'REJETE' AND rejection_reason IS NOT NULL AND btrim(rejection_reason) <> '')
        OR (status <> 'REJETE' AND rejection_reason IS NULL)
    ),
    ADD CONSTRAINT ck_cra_validation CHECK (
        (status = 'VALIDE' AND validated_by IS NOT NULL AND validated_at IS NOT NULL AND validated_by <> user_id)
        OR (status <> 'VALIDE' AND validated_by IS NULL AND validated_at IS NULL)
    );

COMMIT;
