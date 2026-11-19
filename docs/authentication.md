# Authentification CRA : implementation et verification manuelle

> Document historique de la premiere implementation. Pour les classes et la gestion des erreurs actuelles apres simplification, voir [backend-audit.md](backend-audit.md). Les anciens codes d'erreur du controleur et les informations historiques sur les comptes ou contraintes ne decrivent pas necessairement l'etat actuel. La collection Postman existante n'a pas ete actualisee pendant l'audit.

## Perimetre

Backend uniquement. Aucun changement du frontend, aucune migration, aucun compte cree pendant cette intervention. Pas de suite JUnit/Mockito/E2E ajoutee. Le test `contextLoads` existant n'a pas ete execute.

La table `public.users` et ses colonnes sont conservees. `role` reste ordinal : ADMIN=0, MANAGER=1, COLLABORATEUR=2. Ne pas reordonner cet enum. Hibernate utilise maintenant `ddl-auto=validate` : un schema incompatible provoque un echec au demarrage, jamais une mise a jour automatique.

## Classes

- `SecurityConfig` : BCrypt (cout 12), AuthenticationManager, sessions desactivees, validation JWT HS256, CORS et regles de routes. Cle Base64 obligatoire, au moins 32 octets. Verification de la signature, expiration, emetteur et audience `cra-api`. La tolerance d'horloge du validateur Spring est de 60 secondes.
- `AccountService` : recherche par email sans tenir compte de la casse et avec suppression des espaces aux extremites. Refuse les emails ambigus (plusieurs comptes), les comptes inactifs, les roles absents et les mots de passe absents. Relit le compte sur chaque requete Bearer : une desactivation ou un changement de role prend effet sans attendre l'expiration du JWT.
- `AuthController` : login via AuthenticationManager, emission du token, lecture du profil courant par identifiant.
- `AuthDtos` : contrats de requete/reponse, validation email et mot de passe, aucune exposition du hash. Maximum BCrypt : 72 octets UTF-8. Les representations textuelles des DTO contenant des credentials sont masquees.
- `ApiErrors` : erreurs JSON de validation, authentification, autorisation et indisponibilite de base au niveau du controleur. Aucun detail d'exception SQL ni credential renvoye.
- `TestUserProvisioner` : utilitaire CLI manuel, jamais enregistre comme bean ni execute au demarrage. Son execution explicite peut inserer un compte apres confirmation. Il ne modifie aucun compte existant ni le schema.
- `userRepo` : ajout de la recherche des comptes par email. Les classes vides `UserService` et `UserController` sont conservees.

## Configuration et lancement (PowerShell)

Depuis la racine du projet, fournir les secrets uniquement dans l'environnement du processus ou via un gestionnaire de secrets. Aucun fichier `.env` n'est charge automatiquement.

```powershell
$env:DB_URL = 'jdbc:postgresql://localhost:5432/demopfe'
$env:DB_USERNAME = 'postgres'
$dbCredential = Get-Credential -UserName $env:DB_USERNAME -Message 'Identifiants PostgreSQL locaux'
$env:DB_PASSWORD = $dbCredential.GetNetworkCredential().Password

# Generer une cle aleatoire pour le developpement, sans l'afficher ni l'ecrire dans un fichier.
$jwtKeyBytes = New-Object byte[] 32
$jwtRng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
try { $jwtRng.GetBytes($jwtKeyBytes) } finally { $jwtRng.Dispose() }
$env:JWT_SECRET = [Convert]::ToBase64String($jwtKeyBytes)

mvn -DskipTests package
java -jar target/demopfe-0.0.1-SNAPSHOT.jar
```

`DB_PASSWORD` et `JWT_SECRET` sont obligatoires. Aucun mot de passe de base ni secret JWT n'a de valeur de secours dans le code. Regenerer JWT_SECRET invalide tous les tokens anterieurs. Pour conserver les sessions entre redemarrages, conserver cette cle dans un gestionnaire de secrets et la reutiliser. Ne pas la copier dans le depot. Le serveur ecoute sur 8081 ; CORS accepte par defaut `http://localhost:4200`, configurable via `CORS_ALLOWED_ORIGINS` (origines separees par virgules).

Pour un lancement strictement en lecture seule, utiliser :

```powershell
$env:DB_URL = 'jdbc:postgresql://localhost:5432/demopfe?options=-c%20default_transaction_read_only%3Don'
```

Cette URL a ete utilisee pour la verification. Le mode normal n'effectue pas non plus d'ecriture lors du login ou de `/me`.

## Contrat HTTP

`POST /api/auth/login`, `Content-Type: application/json` :

```json
{"email":"collaborateur@example.test","password":"<mot-de-passe-saisi>"}
```

Reponse 200 :

```json
{
  "accessToken": "<jwt>",
  "tokenType": "Bearer",
  "expiresIn": 900,
  "user": {
    "id": 1,
    "firstName": "Prenom",
    "lastName": "Nom",
    "email": "collaborateur@example.test",
    "role": "COLLABORATEUR"
  }
}
```

`GET /api/auth/me` avec `Authorization: Bearer <jwt>` renvoie l'objet `user` ci-dessus. Pas de cookie d'authentification, pas de session HTTP, pas de refresh token pour cette premiere version. Le client supprime le token a la deconnexion ; cela ne revoque pas une copie deja obtenue avant son expiration. Utiliser HTTPS hors du developpement local.

Les roles du token sont informatifs : les autorisations utilisent le role actuel relu en base. `/api/admin/**` exige ADMIN ; `/api/manager/**` exige ADMIN ou MANAGER. Le reste exige une authentification, sauf POST login. Ces prefixes sont des politiques pour les futures routes metier ; aucun endpoint admin/manager factice n'a ete ajoute.

Erreurs d'authentification :

| Situation | HTTP | code |
| --- | --- | --- |
| Email inconnu, mot de passe incorrect, compte inactif ou compte ambigu | 401 | INVALID_CREDENTIALS |
| Route protegee sans token | 401 | UNAUTHORIZED |
| Token malforme, signature incorrecte, expire ou compte du token inutilisable | 401 | INVALID_TOKEN |
| Role insuffisant | 403 | ACCESS_DENIED |
| Email invalide, champ vide, JSON incorrect ou limite BCrypt depassee | 400 | INVALID_REQUEST |
| Base indisponible pendant l'execution du controleur | 503 | SERVICE_UNAVAILABLE |

Format : `{"code":"INVALID_CREDENTIALS","message":"Identifiants invalides."}`. Les messages sont volontairement identiques pour un compte absent ou desactive. Les refus CORS sont geres par Spring avant les controleurs.

## Proposition de creation securisee de comptes de test

L'utilitaire est fourni mais aucune creation n'a ete executee sur la base. Seul son refus de demarrer sans console interactive a ete verifie. Son execution complete constitue une insertion explicite et doit etre autorisee avant utilisation. Aucun endpoint public d'inscription ni seed automatique n'est introduit.

Dans un vrai terminal interactif, apres compilation, avec DB_PASSWORD defini et DB_URL pointant sur la base de developpement (sans option lecture seule) :

```powershell
java '-Dloader.main=com.esprit.demopfe.auth.TestUserProvisioner' -cp target/demopfe-0.0.1-SNAPSHOT.jar org.springframework.boot.loader.launch.PropertiesLauncher COLLABORATEUR true
```

Le programme demande email, prenom, nom, mot de passe masque et confirmation du mot de passe (minimum 12 caracteres, maximum 72 octets UTF-8). Il affiche la cible puis demande `CREER` avant l'insertion. Le mot de passe est hache avec BCrypt cout 12 ; les requetes sont parametrees, les doublons refuses et l'insertion transactionnelle. Aucun mot de passe ou hash n'est affiche. Il n'a pas besoin de JWT_SECRET et ne lance pas le serveur Spring.

Pour preparer le scenario compte desactive, creer un deuxieme compte avec une autre adresse et les arguments `COLLABORATEUR false`. Les comptes ADMIN et MANAGER peuvent etre prepares de la meme facon en changeant le premier argument, uniquement si necessaire. Aucun compte existant n'est ecrase.

La base n'a toujours pas de contrainte d'unicite email. L'utilitaire serialise sa verification et son insertion avec un verrou transactionnel, mais une future fonctionnalite de creation de comptes devra traiter cette contrainte explicitement. Aucune migration n'est effectuee ici.

## Postman

Importer `CRA-Auth.postman_collection.json`. Creer et selectionner un environnement local, puis definir `activeEmail` (compte COLLABORATEUR actif) et `disabledEmail` (autre compte inactif). Conserver les mots de passe dans Postman Vault sous `cra-active-password` et `cra-disabled-password`. La collection ne contient aucun secret reel.

Executer 01 puis 02 : la connexion enregistre `accessToken` et `expectedUserId` dans l'environnement local. Executer ensuite 03 a 08 pour les refus et la validation. Le scenario 09 expire doit etre execute separement apres 15 minutes et 60 secondes de tolerance, sans refaire le login. Ne jamais exporter/committer l'environnement contenant les tokens, ni partager les sorties de login contenant un JWT.

La requete 07 utilise `/api/admin/access-check` uniquement pour traverser la regle de securite. Un COLLABORATEUR doit recevoir 403 avant le routage. Un ADMIN recevrait 404 car cette route metier n'existe pas ; un 404 ne constitue donc pas un test d'endpoint admin.

## Resultats effectivement verifies

Voir `verification-auth.md` pour les commandes executees et les limites. Les assertions Postman sont preparees, pas declarees executees. Aucun succes de login, refus d'un vrai compte desactive ou refus 403 avec un compte authentifie ne peut etre confirme sur une table vide sans creer les comptes correspondants.

References utilisees : [AuthenticationManager et DaoAuthenticationProvider](https://docs.spring.io/spring-security/reference/servlet/authentication/passwords/), [validation JWT Spring Security](https://docs.spring.io/spring-security/reference/servlet/oauth2/resource-server/jwt.html).
