# Verification backend authentication - 11 novembre 2026

## Compilation et demarrage

Commande executee :

```powershell
mvn -B -ntp '-Dmaven.repo.local=C:\Users\Amine\.m2\repository' -DskipTests package
```

Resultat final : BUILD SUCCESS. Sources et test existant compiles avec la cible Java 17, sur un JDK 21. Les tests JUnit n'ont pas ete executes (Tests are skipped).

Lancement du JAR final avec DB_PASSWORD fourni au processus, JWT_SECRET aleatoire en memoire, et DB_URL configurant les sessions PostgreSQL en lecture seule. Aucun secret n'a ete ecrit dans le depot. Le demarrage final confirme :

- PostgreSQL 18.6 accessible par JDBC ;
- EntityManagerFactory initialise avec Hibernate en mode validate ;
- repository et AccountService charges ;
- Tomcat demarre sur 8081 ;
- Started DemopfeApplication in 13.343 seconds.

Le serveur de verification a ensuite ete arrete.

## Appels HTTP reellement executes sur le JAR final

Controles via HttpClient PowerShell, avec assertion du statut et du code JSON (ou de l'en-tete CORS). Aucun de ces appels n'ecrit en base.

| Cas | Attendu et observe | Resultat |
| --- | --- | --- |
| GET /api/auth/me sans JWT | 401 UNAUTHORIZED | Conforme |
| GET /api/auth/me avec JWT malforme | 401 INVALID_TOKEN | Conforme |
| POST login avec email inexistant | 401 INVALID_CREDENTIALS | Conforme |
| POST login avec email invalide et mot de passe vide | 400 INVALID_REQUEST | Conforme |
| POST login avec JSON malforme | 400 INVALID_REQUEST | Conforme |
| POST login avec mot de passe de 40 caracteres e accent aigu, soit 80 octets UTF-8 | 400 INVALID_REQUEST | Conforme |
| GET /api/admin/access-check sans JWT | 401 UNAUTHORIZED | Conforme |
| Preflight OPTIONS login depuis http://localhost:4200 | 200, Access-Control-Allow-Origin: http://localhost:4200 | Conforme |
| Preflight OPTIONS login depuis https://untrusted.example | 403, sans autorisation d'origine | Conforme |

La configuration CORS a ete corrigee apres un premier controle sans en-tetes : la source est maintenant injectee explicitement dans la chaine Spring Security. Les resultats ci-dessus proviennent de la relance suivant cette correction.

## Integrite des donnees et limites

Une verification SELECT en lecture seule a confirme que users contient toujours zero ligne, avec les sept colonnes existantes et role en smallint. Aucune insertion, suppression, migration ou creation de table n'a ete executee. L'identifiant est bien une colonne identity PostgreSQL.

Non executes faute de comptes de test, et donc non declares valides :

- connexion reussie avec un vrai compte et emission du JWT ;
- GET /api/auth/me avec le JWT issu d'un login ;
- mauvais mot de passe sur un compte existant ;
- refus d'un compte desactive avec son vrai mot de passe ;
- refus 403 d'un COLLABORATEUR authentifie sur /api/admin/** ;
- expiration et signature alteree d'un token initialement valide.

La collection Postman prepare ces scenarios ; elle n'a pas ete executee dans Postman pendant cette intervention. La creation des comptes de test reste une operation manuelle explicite.

L'utilitaire TestUserProvisioner a ete compile et son lancement via PropertiesLauncher a ete verifie sans console interactive : il s'arrete comme prevu avant toute connexion/insertion. Son parcours complet de creation n'a pas ete execute.
