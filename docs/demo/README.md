# CRA de démonstration au 14 décembre 2026

Préparation pour PostgreSQL et psql 18. Le fichier demopfe_schema_only.sql est l’export historique de structure. Il ne fait pas partie du chargement. La base demopfe_demo doit déjà avoir ses six tables vides. Ne pas rejouer les migrations.

## Préparer les identifiants localement

Utiliser Windows PowerShell 5.1 sous son propre compte Windows, depuis la racine du dépôt, sans transcription, trace ou débogueur. Le script utilise le JDK 21 du PATH et les JAR Maven locaux spring-security-crypto 7.1.2 et commons-logging 1.3.6 dans `$HOME\.m2\repository`. Il ne se connecte jamais à PostgreSQL.

```powershell
.\docs\demo\DemoCredentials.ps1 -Prepare
```

Exécuter une seule fois. Le script lit les profils de `00_load_demo.sql` sans exécuter de SQL. Il crée `%LOCALAPPDATA%\CRA-Demo\comptes-demo.txt` en UTF-8 et refuse de remplacer un fichier existant. Chaque ligne suit le format `Code utilisateur | Nom | Email | Mot de passe`. Ouvrir le fichier localement dans le Bloc-notes pour consulter les identifiants.

Les 26 mots de passe aléatoires distincts de 24 caractères sont en clair. Réserver le fichier aux essais locaux, éviter les captures et le partage d’écran, ne pas le copier dans le projet ni réutiliser ces mots de passe ailleurs. Conserver son contenu et son ordre.

Les modes `-Prepare` et `-Session` vérifient chaque mot de passe avec Spring Security BCryptPasswordEncoder (coût 12). Seul le mode Session relit les identifiants pour transmettre les empreintes. Un nouveau sel est utilisé à chaque passage, donc les empreintes changent sans changer les mots de passe.

## Chargement futur après autorisation uniquement

Arrêter les accès applicatifs à la démo. Vérifier le serveur et la base cible. Dans une console PowerShell dédiée, lancer les commandes ensemble. Le mot de passe demandé par psql est celui du rôle PostgreSQL local.

```powershell
try {
    .\docs\demo\DemoCredentials.ps1 -Session -ErrorAction Stop
    if (-not $env:CRA_DEMO_BCRYPT_JSON) { throw 'Empreintes absentes' }
    & 'C:\Program Files\PostgreSQL\18\bin\psql.exe' -X -W -h localhost -p 5432 -U postgres -d demopfe_demo -v ON_ERROR_STOP=1 -f .\docs\demo\00_load_demo.sql
    if ($LASTEXITCODE -ne 0) { throw 'Chargement interrompu' }
} finally {
    Remove-Item Env:CRA_DEMO_BCRYPT_JSON -ErrorAction SilentlyContinue
}
```

Le mode Session place uniquement les 26 empreintes dans un objet JSON compact en mémoire pour le processus PowerShell et ses enfants. Fermer la console après usage. Ne pas afficher les variables d’environnement, utiliser de trace ou exporter cette variable dans IntelliJ. Les processus lancés avec le même compte Windows peuvent accéder aux secrets de ce profil.

Le script exige psql 18 et le rôle local postgres pour les réglages de session. Il refuse une variable absente ou vide. La commande `\bind` transmet le JSON séparément du SQL et les deux paramètres de journalisation des valeurs liées sont désactivés uniquement pour la transaction. Les erreurs de conversion et de contrainte des empreintes sont remplacées par un message générique. Ne pas activer de journalisation externe des paramètres.

Vérifier le code de sortie nul et le COMMIT final. En cas d’erreur, la session psql se termine sans valider les lignes. Les séquences peuvent avoir avancé. Ne pas les réinitialiser. Ne pas relancer sur une base alimentée.

Les deux nouveaux scripts contrôlent le nom exact de la base. Le chargement verrouille les six tables contre les écritures concurrentes, refuse toute ligne préexistante et vérifie la date de référence. Les tables de préparation sont temporaires. Les clés des tables métier sont toutes générées par PostgreSQL. Les liens sont résolus par email ou nom de catalogue.

Le fichier `01_verify_demo.sql` est inclus avant le commit. Il est également consultable seul avec la même commande en remplaçant le nom de fichier. Il contrôle le jeu initial et peut signaler des écarts après des modifications légitimes en soutenance.

## Profils fictifs

Adresse de connexion obtenue en passant le code en minuscules et en ajoutant `@nova.example`, par exemple `c06@nova.example`. A = ADMIN (0), M = MANAGER (1), C = COLLABORATEUR (2). Le premier projet est le principal. Les autres représentent des interventions secondaires.

| Code | Identité | Manager | Projets | Activité dominante / variante |
|---|---|---|---|---|
| A01 | Nadia Salem | - | — | Administration |
| A02 | Youssef Gharbi | - | — | Administration |
| M01 | Karim Trabelsi | - | Nova Interne, Atlas Banking, Horizon ERP, Insight BI | Analyse / Réunions |
| M02 | Inès Mansouri | M01 | Atlas Banking, Horizon ERP, TalentFlow RH, MedLink, Retail Connect, Nova Interne | Analyse / Backend |
| M03 | Mohamed Mansour | M01 | Retail Connect, Atlas Banking, Horizon ERP, TalentFlow RH, MedLink, Nova Interne | Analyse / Frontend |
| M04 | Sarra Khelifi | M01 | CloudOps, Atlas Banking, Horizon ERP, MedLink, Retail Connect, Nova Interne | Tests / Déploiement |
| C01 | Amira Jaziri | M01 | Atlas Banking, Horizon ERP, Nova Interne | Analyse / Documentation |
| C02 | Mehdi Cherif | M01 | Insight BI, Atlas Banking | Analyse / Tests |
| C03 | Salma Ayari | M01 | Horizon ERP, TalentFlow RH | Analyse / Maintenance |
| C04 | Anis Bouaziz | M01 | Atlas Banking, Horizon ERP, CloudOps | Analyse / Backend |
| C05 | Rania Hammami | M01 | TalentFlow RH, Retail Connect | Analyse / Tests |
| C06 | Ahmed Younes | M02 | Atlas Banking, Nova Interne | Backend / Corrections |
| C07 | Mariem Guesmi | M02 | Horizon ERP, TalentFlow RH | Backend / Tests |
| C08 | Oussama Chaabane | M02 | MedLink, Atlas Banking | Backend / Documentation |
| C09 | Nour Baccouche | M02 | TalentFlow RH, Retail Connect | Backend / Corrections |
| C10 | Fares Abid | M02 | Retail Connect, Horizon ERP, Nova Interne | Maintenance / Corrections |
| C11 | Lina Rekik | M03 | Atlas Banking, TalentFlow RH | Frontend / Corrections |
| C12 | Aziz Dridi | M03 | Retail Connect, Horizon ERP | Frontend / Tests |
| C13 | Yasmine Kacem | M03 | TalentFlow RH, MedLink, Retail Connect | Analyse / Frontend |
| C14 | Khalil Amri | M03 | MedLink, Retail Connect | Frontend / Corrections |
| C15 | Emna Saidi | M03 | Horizon ERP, Atlas Banking, Nova Interne | Frontend / Backend |
| C16 | Malek Zouari | M04 | Atlas Banking, Horizon ERP | Tests / Corrections |
| C17 | Asma Haddad | M04 | TalentFlow RH, MedLink | Tests / Analyse |
| C18 | Wael Feki | M04 | CloudOps, Atlas Banking, Nova Interne | Déploiement / Maintenance |
| C19 | Hiba Messaoudi | M04 | Retail Connect, MedLink | Tests / Backend |
| C20 | Sami Louati | M04 | CloudOps, Insight BI, Nova Interne | Déploiement / Documentation |

## Historique et scénarios

- Mai à octobre, 23 personnes ont chacune six CRA validés. M01 sans supérieur ne peut pas soumettre. Les validations interviennent au début du mois suivant par le supérieur direct.
- Novembre, 14 validés, 4 soumis (C03, C08, C12, C16), 2 rejetés (C09, C17), 1 brouillon (C14). C10 et C20 sont sans CRA. M02 peut traiter C08 et C09 peut compléter le 18 novembre avant une nouvelle soumission.
- Décembre, 16 brouillons partiels et 8 personnes sans CRA. Aucun statut NON_COMMENCE n’est enregistré. Les scripts construisent les états finaux directement, sans simuler les appels HTTP.
- Sur les jours de semaine, alternance déterministe des missions et des fractions selon le profil, le jour et la phase du mois. Calendrier fictif excluant le 1er mai et le 25 décembre, sans calendrier légal national. Les pourcentages sont des seuils de répartition, pas des quotas garantis.
- C06 est spécialisé sur Atlas. C07 passe progressivement de Horizon ERP à TalentFlow RH. C11 a une semaine de congés en août et une demi-journée autorisée le 19 novembre. C18 a une absence maladie le 15 septembre. Les commentaires ne contiennent aucun détail médical.
- Pour une future évaluation, utiliser les mois validés antérieurs à la date de prédiction, réserver un mois ultérieur à la comparaison et exclure les absences ponctuelles des suggestions de travail. Les données sont synthétiques.
