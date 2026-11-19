# Gestion des utilisateurs

## Fichiers

Dans `src/main/java/com/esprit/demopfe/user` :

- `UserController` : routes REST, validation des corps JSON, identifiant de l'acteur issu du JWT.
- `UserService` : transactions, creation, modification, statut et protections metier.
- `CreateUserRequest` : champs obligatoires, email normalise, mot de passe de 8 caracteres minimum et 72 octets UTF-8 maximum. Son toString masque les donnees.
- `UpdateUserRequest` : remplacement du prenom, nom, email et role, sans modification du mot de passe.
- `UpdateUserStatusRequest` : Boolean active obligatoire.
- `UserResponse` : identite, role et statut, sans mot de passe ni hash.
- `UserRepository` (modifie) : verification d'email selon lower(trim(email)) et comptage des ADMIN actifs.

User, Role, AuthService, SecurityConfig et application.properties restent inchanges. Le changement deja present dans LoginRequest avant cette intervention a ete conserve.

## Postman

Base : `http://localhost:8081`. Toutes les routes exigent `Authorization: Bearer <JWT ADMIN>`.

| Methode | Route | Resultat |
| --- | --- | --- |
| GET | /api/admin/users?page=0&size=20 | 200, page incluant actifs et inactifs, triee par id croissant |
| POST | /api/admin/users | 201, UserResponse et en-tete Location |
| PUT | /api/admin/users/{id} | 200, UserResponse |
| PATCH | /api/admin/users/{id}/status | 200, UserResponse |

Pagination : page commence a 0, size de 1 a 100. Le tri est impose par id. Les donnees sont dans content de la page.

POST, avec Content-Type application/json :

```json
{
  "firstName": "Alice",
  "lastName": "Martin",
  "email": "alice.martin@example.com",
  "password": "ExempleAChanger42!",
  "role": "COLLABORATEUR"
}
```

PUT : memes champs, sans password. Tous les quatre champs sont obligatoires. Roles possibles : ADMIN, MANAGER, COLLABORATEUR. PATCH : `{"active": false}` ou `{"active": true}`.

Les nouveaux comptes sont actifs, y compris les nouveaux ADMIN. Les emails sont en minuscules sans espaces aux extremites ; les noms sont nettoyes aux extremites. BCrypt utilise le PasswordEncoder existant. Aucune suppression definitive n'est disponible.

## Erreurs

Les erreurs metier utilisent ResponseStatusException et les reponses standards de Spring Boot, sans DTO d'erreur ni exception personnalisee. Le corps exact depend de la configuration Spring Boot ; les anciens codes metier personnalises ne sont plus fournis. Le message passe a ResponseStatusException n'est pas necessairement expose dans le JSON par defaut.

- 400 : validation, JSON ou parametres invalides.
- 401 : traitement existant des JWT absents/invalides et comptes ineligibles.
- 403 ACCESS_DENIED : role insuffisant, ou acteur ayant perdu son role/statut pendant l'attente du verrou.
- 404 : cible inexistante.
- 409 : email deja utilise, retrait de son propre role ADMIN, desactivation de son propre compte, retrait du role ou desactivation du dernier ADMIN actif.

Seule une violation SQLSTATE 23505 sur uq_users_email_normalized est traduite en conflit d'email. Un unique try/catch dans saveUser couvre les trois operations d'ecriture. saveAndFlush force la verification de la contrainte avant la fin de la methode ; l'exception propagee provoque le rollback. Les autres erreurs d'integrite sont propagees et suivent le traitement standard Spring Boot (500), jamais presentees comme des doublons d'email. La validation (400) utilise Spring MVC ; l'authentification (401) et l'autorisation (403) restent protegees par Spring Security. Le gestionnaire global interne a AuthController a ete supprime lors de l'audit general.

## Transactions et concurrence

Chaque ecriture prend un verrou PostgreSQL `LOCK TABLE public.users IN SHARE ROW EXCLUSIVE MODE`, conserve jusqu'au commit ou rollback. Toutes les ecritures du module suivent cet ordre : verrou, relecture et controle de l'acteur ADMIN actif, lecture de la cible, controles metier, sauvegarde. Le mode READ_COMMITTED explicite permet de voir les modifications validees par la transaction precedente apres l'attente. Aucun compte n'est charge dans la transaction du service avant le verrou ; open-in-view reste false.

Cette solution serialise les ecritures, meme avec plusieurs instances du backend, et conserve les lectures ordinaires possibles. Elle protege aussi le retrait du role ADMIN : deux administrateurs ne peuvent pas se retirer mutuellement leurs droits en utilisant des autorisations devenues obsoletes. Le BCrypt est calcule avant le verrou pour reduire sa duree. Les repetitions du PATCH conservent le meme etat.

L'index unique PostgreSQL reste la garantie finale pour les emails, y compris face a des ecritures externes. Le verrou n'est pas une contrainte permanente imposant un ADMIN actif : un script SQL ou un autre chemin d'ecriture qui n'applique pas ces regles peut supprimer cette condition apres la transaction. Si cette garantie doit couvrir toutes les ecritures externes, proposer une migration avec un mecanisme de controle en base, par exemple un verrou commun et un trigger verifiant l'invariant. Aucune migration n'a ete effectuee. Le cout du verrou de table est une baisse du debit des ecritures, acceptable ici pour une administration peu frequente ; les futurs chemins d'ecriture devront respecter le meme protocole.

## Verification du 19 novembre 2026

- Apres simplification : `mvn -B -ntp '-Dmaven.repo.local=C:\Users\Amine\.m2\repository' -DskipTests compile` : BUILD SUCCESS, 15 sources compilees avec la cible Java 17. Compilation IntelliJ egalement reussie. Aucun nouveau demarrage effectue a cette etape.
- Compilation IntelliJ : reussie, sans erreur.
- `mvn -B -ntp '-Dmaven.repo.local=C:\Users\Amine\.m2\repository' -DskipTests package` : BUILD SUCCESS apres autorisation d'acces au cache Maven local. JAR genere.
- Le wrapper Maven local n'a pas pu demarrer ; Maven installe a ete utilise.
- Demarrage via la configuration IntelliJ DemopfeApplication existante : PostgreSQL 18.6 connecte, EntityManagerFactory initialise, Tomcat sur 8081, Started DemopfeApplication in 5.678 seconds.
- Ce demarrage a precede la simplification des erreurs ; un processus deja lance doit etre redemarre pour charger les modifications.
- Aucun test automatise cree, modifie ou execute ; aucun appel fonctionnel des nouveaux endpoints ni scenario concurrent execute. Ceux-ci restent a verifier manuellement dans Postman.
- Aucun changement du schema, du frontend, de la configuration JWT ou de ddl-auto=validate. Aucun commit ni push.
