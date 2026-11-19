# Bilan du backend — 19 novembre 2026

## Architecture et inventaire

Monolithe Spring Boot, Java cible 17 : Controller → Service → UserRepository → PostgreSQL. Spring Security intervient avant les contrôleurs pour vérifier les JWT et les rôles. Aucun autre package métier que auth et user ; security contient la configuration technique. Aucun microservice, mapper, interface de service, factory ou couche générique supplémentaire.

Les 15 fichiers Java de production sont utilisés :

| Fichier | Rôle | Décision |
| --- | --- | --- |
| DemopfeApplication.java | Point d'entrée et découverte des composants Spring | Conserver |
| auth/AuthController.java | Login, émission du JWT, profil courant et traitement local du refus d'authentification | Conserver, simplifié |
| auth/AuthService.java | Chargement des comptes éligibles et adaptation UserDetailsService pour Spring Security | Conserver |
| auth/LoginRequest.java | Validation de l'email et du mot de passe, limite BCrypt en octets, toString masqué | Conserver |
| auth/LoginResponse.java | JWT et profil retournés au login ; record UserResponse interne pour le profil | Conserver |
| security/SecurityConfig.java | BCrypt, authentification, signature et validation JWT, permissions, CORS, sessions désactivées | Conserver |
| user/User.java | Entité JPA correspondant à users | Conserver ; ancien commentaire de relation manager retiré |
| user/Role.java | ADMIN, MANAGER, COLLABORATEUR | Conserver sans réordonner : stockage ordinal en base |
| user/UserRepository.java | Persistance, recherche d'email normalisé et comptage des ADMIN actifs | Conserver |
| user/UserController.java | Liste paginée, création, modification et statut | Conserver |
| user/UserService.java | Transactions et règles métier, protections de concurrence et sauvegarde | Conserver |
| user/CreateUserRequest.java | Données et validation de création | Conserver |
| user/UpdateUserRequest.java | Données et validation de modification, sans mot de passe | Conserver |
| user/UpdateUserStatusRequest.java | Boolean active obligatoire pour le PATCH | Conserver |
| user/UserResponse.java | Réponse administrative sans mot de passe, avec statut active | Conserver |

Les deux UserResponse se ressemblent mais portent des contrats distincts : le profil d'authentification n'expose pas active, la réponse administrative l'expose. Les fusionner modifierait les API ou créerait un couplage inutile. Même raisonnement pour CreateUserRequest et UpdateUserRequest : la création seule accepte un mot de passe. La petite répétition de normalisation et de validation évite une classe utilitaire supplémentaire.

UserRepository est la seule interface applicative : elle est nécessaire à Spring Data. AuthService implémente une interface Spring Security ; ce n'est pas une abstraction métier superflue. Aucun fichier Java inutilisé identifié dans les sources. Les fichiers compilés sous target ne font pas partie des sources à maintenir.

## Gestion des erreurs après simplification

La classe interne globale AuthController.ErrorHandler et son record ErrorResponse ont été supprimés. Elle interceptait les erreurs de tous les modules malgré son emplacement dans auth. Aucun GlobalExceptionHandler, UserErrorHandler, ApiError, ErrorResponse personnalisé ou classe d'exception métier ne subsiste dans src/main/java.

| Situation | Traitement | HTTP |
| --- | --- | --- |
| Validation @Valid, JSON illisible, paramètre de mauvais type | Spring MVC standard | 400 |
| Pagination hors limites | ResponseStatusException dans UserService | 400 |
| Identifiants invalides au login ou compte devenu inéligible dans /me | Une méthode @ExceptionHandler locale à AuthController, utilisant ProblemDetail de Spring | 401 |
| JWT absent, invalide ou expiré, compte du JWT inéligible | Filtres et points d'entrée Spring Security existants | 401 |
| Rôle insuffisant, acteur ayant perdu ses droits pendant l'attente du verrou | Spring Security et AccessDeniedException | 403 |
| Utilisateur cible absent | ResponseStatusException | 404 |
| Email occupé ou protection métier ADMIN | ResponseStatusException | 409 |
| Erreur SQL autre que le doublon d'email reconnu | Traitement standard Spring Boot | 500 |

Le handler local d'authentification est conservé pour garantir le 401 avec un message générique, sans révéler si un compte existe ou est désactivé. Il ne crée aucune classe dédiée et n'intercepte pas les autres modules. Les erreurs de configuration JWT arrêtent volontairement le démarrage.

Les réponses métier utilisent le format standard de Spring Boot ; les messages de ResponseStatusException ne sont pas nécessairement présents dans le JSON par défaut. Le refus d'authentification du contrôleur utilise ProblemDetail, un type fourni par Spring, sans DTO personnalisé. Les anciens codes INVALID_CREDENTIALS, INVALID_REQUEST et SERVICE_UNAVAILABLE du gestionnaire global disparaissent. Les erreurs SQL n'ont plus de conversion globale en 503. Les filtres de SecurityConfig conservent leurs petits corps JSON code/message et leurs en-têtes existants pour éviter de modifier le comportement JWT davantage. Un client ou une ancienne collection Postman qui vérifie les codes du contrôleur devra être adapté lors de la phase de tests manuels ; le frontend n'a pas été modifié.

Quatre catch subsistent et sont justifiés :

- SecurityConfig : diagnostic sûr d'une clé JWT non Base64.
- AuthService : rejet d'un subject qui n'est pas un identifiant numérique.
- AuthService : adaptation de BadCredentialsException en UsernameNotFoundException pour UserDetailsService.
- UserService : reconnaissance précise de SQLSTATE 23505 et de l'index uq_users_email_normalized, afin de garder 409 sans confondre toutes les erreurs SQL avec un email occupé. saveAndFlush force cette vérification dans la méthode, avant le commit ; l'exception entraîne le rollback.

## Sécurité et concurrence

Conservés : BCrypt coût 12 et limite 72 octets UTF-8, aucune réponse d'entité User brute, JWT signé HS256 avec expiration/émetteur/audience, comptes relus à chaque requête, permissions ADMIN, comptes actifs par défaut, refus de sa propre désactivation ou rétrogradation, protection du dernier ADMIN actif et index unique PostgreSQL.

Le verrou transactionnel de table dans UserService reste nécessaire au protocole actuel : les écritures du module passent une par une, puis relisent l'acteur et la cible avant les vérifications. Le verrou est libéré au commit/rollback, fonctionne entre plusieurs instances et laisse les lectures ordinaires possibles. READ_COMMITTED permet de lire les changements validés par l'écriture précédente après l'attente. Il ralentit les écritures concurrentes, ce qui reste acceptable pour ce module d'administration. Il n'empêche pas un script SQL ultérieur ou un autre chemin sans contrôle métier de supprimer le dernier ADMIN : couvrir aussi ces écritures nécessiterait un mécanisme en base, à concevoir dans une migration explicitement demandée.

La recherche utilisée au login est désormais alignée sur lower(trim(email)), pour accepter aussi les anciennes valeurs stockées avec des espaces aux extrémités. La liste de résultats et le refus de résultats ambigus sont conservés par prudence. Le mot de passe n'est jamais nettoyé ni normalisé.

## Configuration, dépendances et tests existants

pom.xml : les starters Security, OAuth2 Resource Server, Data JPA, Validation et Web MVC ainsi que le pilote PostgreSQL sont nécessaires au code présent. Les trois starters de tests préexistants restent en portée test ; aucune dépendance ajoutée ni mise à jour de version. Leur nettoyage n'est pas nécessaire au MVP et pourra être décidé pendant la phase qualité. Les métadonnées Maven vides sont du modèle initial et n'affectent pas l'architecture.

application.properties : ddl-auto=validate, open-in-view=false, SQL non affiché, secrets DB_PASSWORD/JWT_SECRET dans l'environnement, port 8081 et CORS configurable. Aucun changement. La validation du schéma ne prouve pas à elle seule la présence de tous les index PostgreSQL ; l'index d'email est considéré comme fourni par la migration déjà validée par l'utilisateur. Aucune migration ni inspection des données personnelles pendant cet audit.

src/test contient uniquement DemopfeApplicationTests.java, un contextLoads avec @SpringBootTest. Il dépend d'une base et des secrets configurés. Conservé intact, non exécuté ; aucun test ajouté.

Le wrapper Maven avait échoué lors de la vérification précédente. Sa réparation n'est pas incluse ; Maven installé fonctionne. Les anciennes documentations d'authentification contiennent des noms de classes et états de base historiques ; le présent bilan décrit les sources actuelles.

## Validation effectuée

- Compilation IntelliJ : réussie, aucun problème signalé.
- Maven installé : `mvn -B -ntp '-Dmaven.repo.local=C:\Users\Amine\.m2\repository' -DskipTests package` → BUILD SUCCESS, 15 fichiers de production compilés en cible Java 17, test existant compilé mais non exécuté.
- Démarrage du code audité via la configuration IntelliJ existante avec surcharge temporaire --server.port=0 : PostgreSQL 18.6 accessible, EntityManagerFactory initialisé, requêtes du repository chargées, Tomcat sur le port temporaire 59860, Started DemopfeApplication in 5.602 seconds.
- Instance temporaire arrêtée après vérification, configuration persistante du port inchangée. Une instance plus ancienne éventuellement sur 8081 doit être redémarrée avant les essais du code audité.
- Aucun appel fonctionnel, scénario concurrent ou test automatisé exécuté. Le succès de compilation/démarrage ne valide pas à lui seul ces comportements : vérification manuelle prévue dans Postman.

Fichiers modifiés pendant cet audit : AuthController.java, AuthService.java, UserRepository.java, User.java, docs/user-management.md et note historique dans docs/authentication.md. Fichier créé : docs/backend-audit.md. Aucune nouvelle classe Java, aucune suppression de classe métier ou de DTO API. Aucune modification du frontend, du schéma, des secrets, des tests ou de SecurityConfig ; aucun commit ni push.
