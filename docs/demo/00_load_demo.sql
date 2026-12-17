\set ON_ERROR_STOP on
DO $guard$
BEGIN
    IF current_database() <> 'demopfe_demo' THEN
        RAISE EXCEPTION 'Base interdite : demopfe_demo exclusivement';
    END IF;
END
$guard$;
\encoding UTF8
\set ECHO none
\unset hashes
\getenv hashes CRA_DEMO_BCRYPT_JSON
\if :{?hashes}
\else
DO $$ BEGIN RAISE EXCEPTION 'CRA_DEMO_BCRYPT_JSON absente'; END $$;
\endif
BEGIN;
SET LOCAL log_parameter_max_length = 0;
SET LOCAL log_parameter_max_length_on_error = 0;
SET LOCAL search_path = pg_catalog, pg_temp;
SET LOCAL TIME ZONE 'Europe/Paris';
SET LOCAL lock_timeout = '5s';

-- Transmettre le JSON séparément du texte SQL, même en cas d'erreur.
SELECT length(btrim($1::text)) > 0 AS has_hashes
\bind :hashes
\gset
\if :has_hashes
\else
DO $$ BEGIN RAISE EXCEPTION 'CRA_DEMO_BCRYPT_JSON vide'; END $$;
\endif

LOCK TABLE public.users, public.projects, public.activities, public.user_project_assignments,
           public.cra, public.cra_entries IN SHARE ROW EXCLUSIVE MODE;

DO $preflight$
BEGIN
    IF current_date < DATE '2026-12-14' THEN
        RAISE EXCEPTION 'Le scénario nécessite le 14 décembre 2026 ou une date ultérieure';
    END IF;
    IF EXISTS (SELECT FROM public.users) OR EXISTS (SELECT FROM public.projects)
       OR EXISTS (SELECT FROM public.activities) OR EXISTS (SELECT FROM public.user_project_assignments)
       OR EXISTS (SELECT FROM public.cra) OR EXISTS (SELECT FROM public.cra_entries) THEN
        RAISE EXCEPTION 'Chargement refusé : les six tables doivent être vides';
    END IF;
END
$preflight$;

-- Les numéros de projet et d'activité sont des codes de scénario, jamais des clés SQL.
CREATE TEMP TABLE profiles (
    code text PRIMARY KEY, prenom text, nom text, chef text REFERENCES profiles(code),
    projets int[], principale int, variante int, part_secondaire int,
    email text GENERATED ALWAYS AS (lower(code) || '@nova.example') STORED
) ON COMMIT DROP;

INSERT INTO profiles (code, prenom, nom, chef, projets, principale, variante, part_secondaire) VALUES
    ('A01', 'Nadia', 'Salem', NULL, '{}', 0, 0, 0),
    ('A02', 'Youssef', 'Gharbi', NULL, '{}', 0, 0, 0),
    ('M01', 'Karim', 'Trabelsi', NULL, '{8,1,2,6}', 3, 6, 25),
    ('M02', 'Inès', 'Mansouri', 'M01', '{1,2,3,4,5,8}', 3, 1, 40),
    ('M03', 'Mohamed', 'Mansour', 'M01', '{5,1,2,3,4,8}', 3, 2, 45),
    ('M04', 'Sarra', 'Khelifi', 'M01', '{7,1,2,4,5,8}', 4, 8, 40),
    ('C01', 'Amira', 'Jaziri', 'M01', '{1,2,8}', 3, 7, 20),
    ('C02', 'Mehdi', 'Cherif', 'M01', '{6,1}', 3, 4, 15),
    ('C03', 'Salma', 'Ayari', 'M01', '{2,3}', 3, 9, 30),
    ('C04', 'Anis', 'Bouaziz', 'M01', '{1,2,7}', 3, 1, 35),
    ('C05', 'Rania', 'Hammami', 'M01', '{3,5}', 3, 4, 40),
    ('C06', 'Ahmed', 'Younes', 'M02', '{1,8}', 1, 5, 10),
    ('C07', 'Mariem', 'Guesmi', 'M02', '{2,3}', 1, 4, 20),
    ('C08', 'Oussama', 'Chaabane', 'M02', '{4,1}', 1, 7, 30),
    ('C09', 'Nour', 'Baccouche', 'M02', '{3,5}', 1, 5, 25),
    ('C10', 'Fares', 'Abid', 'M02', '{5,2,8}', 9, 5, 35),
    ('C11', 'Lina', 'Rekik', 'M03', '{1,3}', 2, 5, 15),
    ('C12', 'Aziz', 'Dridi', 'M03', '{5,2}', 2, 4, 25),
    ('C13', 'Yasmine', 'Kacem', 'M03', '{3,4,5}', 3, 2, 35),
    ('C14', 'Khalil', 'Amri', 'M03', '{4,5}', 2, 5, 20),
    ('C15', 'Emna', 'Saidi', 'M03', '{2,1,8}', 2, 1, 40),
    ('C16', 'Malek', 'Zouari', 'M04', '{1,2}', 4, 5, 25),
    ('C17', 'Asma', 'Haddad', 'M04', '{3,4}', 4, 3, 30),
    ('C18', 'Wael', 'Feki', 'M04', '{7,1,8}', 8, 9, 20),
    ('C19', 'Hiba', 'Messaoudi', 'M04', '{5,4}', 4, 1, 35),
    ('C20', 'Sami', 'Louati', 'M04', '{7,6,8}', 8, 7, 15);

CREATE TEMP TABLE demo_input (payload text NOT NULL) ON COMMIT DROP;
INSERT INTO demo_input VALUES ($1)
\bind :hashes
\g
\unset hashes

CREATE TEMP TABLE credentials (code text PRIMARY KEY REFERENCES profiles(code), hash text UNIQUE NOT NULL)
ON COMMIT DROP;
DO $credentials$
BEGIN
    IF NOT (SELECT payload IS JSON OBJECT WITH UNIQUE KEYS FROM demo_input) THEN
        RAISE EXCEPTION 'Objet JSON attendu';
    END IF;
    INSERT INTO credentials
    SELECT key, value FROM demo_input CROSS JOIN LATERAL jsonb_each_text(payload::jsonb);
    IF (SELECT count(*) FROM credentials) <> 26 OR EXISTS (
        SELECT FROM credentials WHERE hash !~ '^\$2[aby]\$12\$[./A-Za-z0-9]{53}$'
    ) THEN
        RAISE EXCEPTION 'Format BCrypt invalide';
    END IF;
EXCEPTION WHEN OTHERS THEN
    -- Les erreurs natives de clé unique ou de conversion peuvent inclure les valeurs.
    RAISE EXCEPTION 'CRA_DEMO_BCRYPT_JSON invalide : 26 codes et empreintes BCrypt distinctes de coût 12 attendus';
END
$credentials$;

-- Attribution du responsable à l'insertion, dans l'ordre hiérarchique.
DO $team$
DECLARE niveau int;
BEGIN
    FOR niveau IN 0..2 LOOP
        INSERT INTO public.users(first_name,last_name,email,password,role,active,manager_id)
        SELECT p.prenom,p.nom,p.email,k.hash,
               CASE left(p.code,1) WHEN 'A' THEN 0 WHEN 'M' THEN 1 ELSE 2 END,
               true, m.id
        FROM profiles p JOIN credentials k USING(code)
        LEFT JOIN public.users m ON m.email = lower(p.chef) || '@nova.example'
        WHERE CASE WHEN p.chef IS NULL THEN 0 WHEN p.code LIKE 'M%' THEN 1 ELSE 2 END = niveau;
    END LOOP;
END
$team$;

CREATE TEMP TABLE missions (num int PRIMARY KEY, nom text, objet text) ON COMMIT DROP;
INSERT INTO missions VALUES
    (1,'Atlas Banking','Espace bancaire et gestion des bénéficiaires'),
    (2,'Horizon ERP','Gestion des stocks et des commandes'),
    (3,'TalentFlow RH','Portail collaborateur et gestion des congés'),
    (4,'MedLink','Planification des rendez-vous'),
    (5,'Retail Connect','Catalogue et parcours de commande en ligne'),
    (6,'Insight BI','Indicateurs de performance et reporting'),
    (7,'CloudOps','Déploiement et supervision des services'),
    (8,'Nova Interne','Formation et coordination interne');
INSERT INTO public.projects(name,description,active) SELECT nom,objet,true FROM missions;

CREATE TEMP TABLE tasks (num int PRIMARY KEY, nom text, note text) ON COMMIT DROP;
INSERT INTO tasks VALUES
    (1,'Développement backend','Intégration des règles de gestion'),
    (2,'Développement frontend','Ajustement des formulaires et de la navigation'),
    (3,'Analyse et conception','Revue des spécifications du sprint'),
    (4,'Tests et recette','Vérification des parcours prioritaires'),
    (5,'Correction d’anomalies','Résolution des retours de recette'),
    (6,'Réunion de projet','Coordination de l’équipe'),
    (7,'Documentation technique','Mise à jour du guide technique'),
    (8,'Déploiement et infrastructure','Préparation de la livraison'),
    (9,'Maintenance applicative','Suivi des incidents'),
    (10,'Formation interne','Atelier de partage technique'),
    (11,'Congé payé',NULL),(12,'Congé maladie',NULL),(13,'Absence autorisée',NULL);
INSERT INTO public.activities(name,type,active)
SELECT nom, CASE WHEN num <= 10 THEN 'TRAVAIL' ELSE 'ABSENCE' END,true FROM tasks;

INSERT INTO public.user_project_assignments(user_id,project_id)
SELECT u.id,j.id FROM profiles p JOIN public.users u USING(email)
JOIN missions m ON m.num = ANY(p.projets) JOIN public.projects j ON j.name=m.nom;

-- Six mois clôturés, novembre en cours de traitement et décembre au 14/12.
INSERT INTO public.cra(user_id,year,month,status,validated_by,validated_at,rejection_reason)
SELECT u.id,2026,m,etat,
       CASE WHEN etat='VALIDE' THEN u.manager_id END,
       CASE WHEN etat='VALIDE' THEN
         (SELECT d::date + time '10:00' + right(p.code,2)::int * interval '11 minutes'
          FROM generate_series(make_date(2026,m+1,1)::timestamp,make_date(2026,m+1,5)::timestamp,interval '1 day') d
          WHERE extract(isodow FROM d)<=5 ORDER BY d LIMIT 1 OFFSET (right(p.code,2)::int % 3))
       END,
       CASE WHEN etat='REJETE' THEN 'Merci de compléter la demi-journée manquante du 18 novembre.' END
FROM profiles p JOIN public.users u USING(email)
CROSS JOIN generate_series(5,12) m
CROSS JOIN LATERAL (
    SELECT CASE
        WHEN m=12 THEN 'BROUILLON'
        WHEN m<11 THEN 'VALIDE'
        WHEN code IN ('C03','C08','C12','C16') THEN 'SOUMIS'
        WHEN code IN ('C09','C17') THEN 'REJETE'
        WHEN code='C14' THEN 'BROUILLON'
        ELSE 'VALIDE' END AS etat
) s
WHERE (m<=11 AND code NOT IN ('A01','A02','M01') AND (m<>11 OR code NOT IN ('C10','C20')))
   OR (m=12 AND (u.role=1 OR code BETWEEN 'C01' AND 'C12'));

-- Calendrier fictif. Le décalage propre au profil reste stable entre chargements.
WITH days AS (
    SELECT c.id AS cra_id,c.status,c.month,p.*,d::date AS jour,
           extract(isodow FROM d)::int AS semaine_jour,
           extract(day FROM d)::int AS numero,
           right(p.code,2)::int + CASE WHEN u.role=1 THEN 20 ELSE 0 END AS profil
    FROM public.cra c JOIN public.users u ON u.id=c.user_id JOIN profiles p USING(email)
    CROSS JOIN LATERAL generate_series(make_date(2026,c.month,1)::timestamp,
        make_date(2026,c.month,1) + interval '1 month - 1 day',interval '1 day') d
    WHERE extract(isodow FROM d)<=5 AND d::date NOT IN (DATE '2026-05-01',DATE '2026-12-25')
), agenda AS (
    SELECT *, (jour - DATE '2026-05-01') * 37 + profil * 13 AS rythme,
           CASE WHEN code='C07' THEN (ARRAY[20,20,30,30,50,70,80,80])[month-4]
                ELSE part_secondaire END AS pct,
           CASE WHEN code='C11' AND jour BETWEEN DATE '2026-08-10' AND DATE '2026-08-14' THEN 11
                WHEN code='C18' AND jour=DATE '2026-09-15' THEN 12
                WHEN code='C11' AND jour=DATE '2026-11-19' THEN 13
                WHEN month IN (7,8) AND month=7+profil%2 AND numero BETWEEN 6+profil%15 AND 8+profil%15 THEN 11
           END AS absence
    FROM days
    WHERE status<>'BROUILLON' OR numero <= CASE WHEN month=11 THEN 17 ELSE 5+profil%10 END
), habits AS (
    SELECT *,
       CASE WHEN rythme%100 >= pct THEN projets[1]
            WHEN cardinality(projets)>2 AND rythme%3=0 THEN projets[3]
            ELSE projets[2] END AS mission,
       CASE WHEN semaine_jour=5 OR (numero>21 AND profil%2=0) OR rythme%7=0
            THEN variante ELSE principale END AS tache,
       CASE WHEN status='REJETE' AND numero=18 THEN 0.50
            WHEN absence IN (11,12) THEN 0.00
            WHEN absence=13 THEN 0.50
            WHEN semaine_jour=1 OR (profil>20 AND semaine_jour=3) THEN 0.75
            WHEN rythme%5=0 THEN 0.50 ELSE 1.00 END AS part
    FROM agenda
), lines AS (
    SELECT h.*,l.projet,l.activite,l.fraction
    FROM habits h CROSS JOIN LATERAL (VALUES
        (mission, CASE WHEN mission=8 AND tache<>6 THEN 10 ELSE tache END,part),
        (CASE WHEN absence IS NULL THEN mission END,
         CASE WHEN absence IS NOT NULL THEN absence
              WHEN part=0.75 AND tache<>6 THEN 6
              WHEN tache=7 THEN 6 ELSE 7 END, CASE WHEN status='REJETE' AND numero=18 THEN 0 ELSE 1.00-part END)
    ) l(projet,activite,fraction)
    WHERE l.fraction>0
)
INSERT INTO public.cra_entries(cra_id,work_date,project_id,activity_id,fraction,comment)
SELECT l.cra_id,l.jour,j.id,a.id,l.fraction,
       CASE WHEN l.rythme%5<2 THEN t.note END
FROM lines l JOIN tasks t ON t.num=l.activite JOIN public.activities a ON a.name=t.nom
LEFT JOIN missions m ON m.num=l.projet LEFT JOIN public.projects j ON j.name=m.nom;

\ir 01_verify_demo.sql
COMMIT;
