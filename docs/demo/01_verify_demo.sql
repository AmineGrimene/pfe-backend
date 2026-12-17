\set ON_ERROR_STOP on
DO $guard$
BEGIN
    IF current_database() <> 'demopfe_demo' THEN
        RAISE EXCEPTION 'Base interdite : demopfe_demo exclusivement';
    END IF;
END
$guard$;
-- Contrôles de l'état initial, également utilisables seuls avant la démonstration.
DO $verify$
BEGIN
    IF (SELECT count(*) FROM public.users)<>26
       OR (SELECT count(*) FROM public.users WHERE role=0)<>2
       OR (SELECT count(*) FROM public.users WHERE role=1)<>4
       OR (SELECT count(*) FROM public.users WHERE role=2)<>20
       OR (SELECT count(*) FROM public.projects WHERE active)<>8
       OR (SELECT count(*) FROM public.activities WHERE active AND type='TRAVAIL')<>10
       OR (SELECT count(*) FROM public.activities WHERE active AND type='ABSENCE')<>3
       OR (SELECT count(*) FROM public.user_project_assignments)<>69 THEN
        RAISE EXCEPTION 'Effectifs, catalogue ou affectations incorrects';
    END IF;

    IF EXISTS (
        SELECT FROM public.users u LEFT JOIN public.users m ON m.id=u.manager_id
        WHERE NOT u.active OR u.password IS NULL OR u.email NOT LIKE '%@nova.example'
           OR (u.role=0 AND u.manager_id IS NOT NULL)
           OR (u.role=2 AND (m.role IS DISTINCT FROM 1 OR NOT m.active))
           OR (u.role=1 AND CASE WHEN u.email='m01@nova.example'
                 THEN u.manager_id IS NOT NULL ELSE m.email IS DISTINCT FROM 'm01@nova.example' END)
    ) OR EXISTS (
        SELECT FROM public.users u WHERE u.role=1 AND
            (SELECT count(*) FROM public.users r WHERE r.manager_id=u.id AND r.role=2)<>5
    ) THEN RAISE EXCEPTION 'Hiérarchie ou comptes incohérents'; END IF;

    IF (SELECT count(*) FROM public.cra WHERE status='VALIDE')<>152
       OR (SELECT count(*) FROM public.cra WHERE status='SOUMIS')<>4
       OR (SELECT count(*) FROM public.cra WHERE status='REJETE')<>2
       OR (SELECT count(*) FROM public.cra WHERE status='BROUILLON')<>17
       OR EXISTS (
          SELECT FROM public.cra c JOIN public.users u ON c.user_id=u.id
          WHERE u.role=0 OR c.year<>2026 OR c.month NOT BETWEEN 5 AND 12
             OR NOT EXISTS (SELECT FROM public.cra_entries e WHERE e.cra_id=c.id)
             OR (c.status<>'BROUILLON' AND (u.manager_id IS NULL OR
                 make_date(c.year,c.month,1)+interval '1 month - 1 day'>current_date))
             OR (c.status='VALIDE' AND (c.validated_by IS DISTINCT FROM u.manager_id
                 OR c.validated_at>now() OR c.validated_at<make_date(c.year,c.month,1)+interval '1 month - 1 day'))
       ) THEN RAISE EXCEPTION 'Périodes, workflow ou validations incohérents'; END IF;

    IF EXISTS (
        SELECT FROM public.cra_entries e JOIN public.cra c ON c.id=e.cra_id
        JOIN public.activities a ON a.id=e.activity_id
        LEFT JOIN public.projects j ON j.id=e.project_id
        WHERE e.work_date>least(current_date,DATE '2026-12-14')
           OR extract(year FROM e.work_date)<>c.year OR extract(month FROM e.work_date)<>c.month
           OR extract(isodow FROM e.work_date)>5 OR NOT a.active
           OR e.fraction NOT IN (0.25,0.50,0.75,1)
           OR (a.type='ABSENCE' AND e.project_id IS NOT NULL)
           OR (a.type='TRAVAIL' AND (j.active IS NOT TRUE OR NOT EXISTS (
               SELECT FROM public.user_project_assignments x
               WHERE x.user_id=c.user_id AND x.project_id=e.project_id)))
    ) THEN RAISE EXCEPTION 'Date, activité, fraction ou projet non autorisé'; END IF;

    IF EXISTS (
        SELECT FROM public.cra_entries e JOIN public.cra c ON c.id=e.cra_id
        GROUP BY e.cra_id,e.work_date,c.status
        HAVING sum(e.fraction)<>CASE WHEN c.status='REJETE' AND e.work_date=DATE '2026-11-18'
                                    THEN 0.50 ELSE 1.00 END
    ) OR EXISTS (
        SELECT FROM public.cra_entries GROUP BY cra_id,work_date,activity_id,project_id HAVING count(*)>1
    ) THEN RAISE EXCEPTION 'Total journalier ou doublon incorrect'; END IF;
END
$verify$;

SELECT month,status,count(*) AS cra FROM public.cra GROUP BY month,status ORDER BY month,status;
SELECT a.type,count(*) AS lignes,sum(e.fraction) AS jours
FROM public.cra_entries e JOIN public.activities a ON a.id=e.activity_id GROUP BY a.type;
