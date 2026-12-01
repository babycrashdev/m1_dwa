# Audit État Actuel (Baseline `2026-11-20` -> Lots 1-4 `2026-12-01`) — `m1_dwa`

- **Date de l'audit** : `2026-11-20`
- **Référence Git** : branche `main` @ [`3e9e678575fc06124ce142882eeb47987f428a2d`](https://github.com/babycrashdev/m1_dwa/commit/3e9e678575fc06124ce142882eeb47987f428a2d) (`3e9e678`, `2026-05-18`)
- **Périmètre** : Backend (`backend/rplaceserv/`), Infrastructure (`backend/docker-compose.yml`, scripts `.sh`, `.env.example`), Frontend (`frontend/rplace-client/`), Git/CI/Documentation (`.github/`, `docs/`, racine).
- **Méthode** : Audit statique intégral + vérifications d'environnement/build en lecture seule stricte (aucune modification du code source).

---

## 1. Journal des vérifications techniques exécutées

| Domaine | Commande / Contrôle | Code retour | Statut | Sortie exacte / Raison |
|---|---|---|---|---|
| Git | `git status --short --branch` | `0` | **OK** | `## main...origin/main` (arbre de travail propre avant création `.agents/`). |
| Git | `git check-ignore -v .agents/ .agents/README.md .agent/ .agent/test` | `0` / `1` | **OK** | `.agent/` ignoré (`.gitignore:2:.agent/`), **`.agents/` NON ignoré** (`git check-ignore -v .agents/` -> exit `1`). |
| Git | `git branch -vv -a` / `git rev-list --left-right --count main...origin/deploy` | `0` | **OK** | `origin/deploy` (`db14d05`) diverge de `main` : `6` commits sur `main` absents de `deploy`, `7` commits sur `deploy` absents de `main`. |
| Backend | `java -version` | `0` | **OK** | `openjdk version "21.0.7" 2025-04-15 LTS` (cible `pom.xml:17` = Java `17`). |
| Backend | `mvn -version` | `0` | **OK** | `Apache Maven 3.9.9` (`mvnw` absent dans `backend/rplaceserv/`). |
| Backend | `cd backend/rplaceserv && mvn test-compile` | `0` | **PASS** | `Compiling 55 source files with javac [debug release 17] to target/classes` ; warning : `GameConfigService.java uses unchecked or unsafe operations` ; `testCompile: No sources to compile` ; `BUILD SUCCESS`. |
| Backend | `cd backend/rplaceserv && mvn -B test` | `0` | **PASS (à vide)** | `surefire:3.1.2:test` -> `[INFO] No tests to run.` ; `BUILD SUCCESS` (`src/test/` inexistant). |
| Infra | `docker --version` ; `docker compose version` | `0` | **OK** | `Docker version 29.8.2, build 7fc2dff` ; `Docker Compose version v5.5.1`. |
| Infra | `docker info` | `1` | **Daemon éteint** | `dial unix /var/run/docker.sock: connect: no such file or directory`. |
| Infra | `cd backend && docker compose config` | `1` | **ÉCHEC** | `9` warnings variables vides puis `env file .../backend/.env not found: no such file or directory`. |
| Infra / DB | `docker compose --env-file .env.example build` + test isolé `mariadb:11.4` + `backend-server` | `0` | **PASS** *(2026-12-01)* | Image `backend-server` construite (multi-stage), `healthcheck.sh` sain sur `mariadb:11.4`, `Started M1DwaApplication in 9.976s`, contrainte `UK` créée sur `slots(user_id, slot_index)`. |
| Backend | `mvn -B test` / `mvn -B verify` (JDK 17) | `0` | **PASS** *(2026-12-01)* | `Tests run: 21, Failures: 0, Errors: 0, Skipped: 0` (`AuthSecurityTest`, `ClickerAntiCheatTest`, `PixelSecurityTest`, `WebSocketSecurityTest`), `BUILD SUCCESS`. |
| Frontend | `npm ci`, `npm run type-check`, `npm run build` | `0` | **PASS** *(2026-12-01)* | `199` modules transformés, `dist/assets/` inclut les `15` sprites `building/*.png`, `vite build` exit `0`. |
| Scripts SH | `podman --version` ; `usql --version` | `127` / `127` | **`NON VÉRIFIÉ`** | `podman: commande introuvable` (`updateDiagramDB.sh`) ; `usql: commande introuvable` (`connectdb.sh`). |
| Frontend | `node -v` ; `npm -v` | `0` | **OK** | `v24.21.0` ; `11.19.0` (compatible `package.json:31` `^20.19.0 \|\| >=22.12.0`). |
| Frontend | `test -d frontend/rplace-client/node_modules` / `dist` | — | **ABSENT** | `node_modules/` et `dist/` absents (`frontend/rplace-client/.env` également absent ; `dist` ignoré par `frontend/rplace-client/.gitignore:12`). |
| Frontend | `npm run type-check` (`vue-tsc --build`), `npm run build` / `build-only` | — | **`NON VÉRIFIÉ`** | `node_modules/` absent (interdiction de lancer `npm install` durant l'audit) et `vite` / `vue-tsc` absents du PATH. |
| Frontend | Lint & Tests (unitaires / E2E) | — | **`NON VÉRIFIÉ` (inexistants)** | Aucun script `lint` ou `test` dans `package.json:6-12`, aucune config ESLint/Prettier/Vitest/Playwright. |

---

## 2. Synthèse par périmètre (Ce qui fonctionne / échoue / reste non vérifié)

- **Backend (`backend/rplaceserv/`)** :
  - **Fonctionne** : code source complet (55 classes Java, 19 fichiers de ressources), compile proprement avec `mvn test-compile` en cible Java 17 (1 seul warning `unchecked`).
  - **Échoue / Manque** : 0 test (`src/test/` inexistant), aucun Maven Wrapper (`mvnw`), pas de `@RestControllerAdvice`, pas de Bean Validation (`@Valid`), pas d'Actuator, pas de migration SQL (Flyway/Liquibase), graves failles de sécurité et bugs de logique.
  - **Non vérifié** : exécution au runtime contre MariaDB (`DatabaseInitService`, DDL Hibernate sur `Slot`).
- **Infrastructure & BDD (`backend/`)** :
  - **Fonctionne** : `docker-compose.yml`, `rplaceserv/Dockerfile` et `.env.example` existent dans le dépôt.
  - **Échoue / Manque** : `docker compose config` échoue sans `backend/.env` ; `docker-compose.yml` n'utilise pas le `Dockerfile` (bind-mount sur `./rplaceserv/target/m1dwa-server-0.2.0.jar`), n'a ni `healthcheck` MariaDB ni `restart` sur `server`, expose `3306` sur `0.0.0.0`, injecte `DB_ROOT_PASSWORD` dans `server` et fige `mariadb:latest`. Scripts `.sh` dépendants de `usql` et `podman` avec credentials en dur.
  - **Non vérifié** : démarrage effectif de la stack Compose (daemon Docker arrêté).
- **Frontend (`frontend/rplace-client/`)** :
  - **Fonctionne** : architecture Vue 3 + Pinia + Axios + `@stomp/stompjs` structurée (108 fichiers dans `src/`), URLs d'API déjà externalisées via `VITE_API_URL` et `VITE_WS_URL` (zéro `localhost` hardcodé dans `src/`).
  - **Échoue / Manque** : pas de `.env` actif ni de fallback/validation, pas de `Dockerfile`/Nginx, pas de `vue-router`, pas de linter ni de tests, plusieurs bugs critiques (flood HTTP 20 POST/s, double `useApp()`, race condition `syncToBackend()`, fuite inter-utilisateurs au `logout()`).
  - **Non vérifié** : `npm run type-check` (notamment sur 8 imports `.ts` explicites) et `npm run build` (notamment l'embarquement Vite des sprites dynamiques `src/assets/building/*.png`) faute de `node_modules/`.
- **Git & CI/CD (`.github/`)** :
  - **Fonctionne** : dépôt Git sain, `main` synchronisée avec `origin/main`.
  - **Échoue / Manque** : 0 workflow de CI/CD (build, type-check, tests, lint), 0 template PR/Issue, 0 `CODEOWNERS`, 0 tag Git, branche `origin/deploy` divergente (7 commits non mergés), `GitlabAutoPush.yml` cassé par URL discordante (`:25` vs `:26`), identités Git fragmentées (6 couples auteur/email pour 3 contributeurs), `.agents/` non ignoré (versionné).

---

## 3. Écarts factuels entre documentation et implémentation

| Document (`fichier:ligne`) | Ce qu'annonce la doc | Réalité constatée dans le dépôt |
|---|---|---|
| `README.md:46-51` | `cd backend/rplaceserv && mvn clean package` puis `cd backend && docker-compose up -d` | Commande `cd backend` cassée si exécutée à la suite (`backend/rplaceserv/backend` n'existe pas) ; omet la création de `backend/.env` et `frontend/rplace-client/.env`. |
| `CONTRIBUTING.md` `[RÉSOLU — 2026-11-29]` | Prérequis `Node.js (v18+)`, `docker-compose up` avant `mvn clean package`, Google Java Style, `ARCHITECTURE.md` racine, `/info` | Mis à jour le `2026-11-29` avec les prérequis réels (`Node ^20.19.0 \|\| >=22.12.0`), le bon ordre Docker/Maven, les commandes CI exactes et le workflow PR d'équipe. |
| `CHANGELOG.md:3,8,20,42` | Dernière version `0.2.0` (`2026-04-20`) ; « externalisation complète des clés secrètes » | **183 commits non documentés** entre `2b0fd49` et `HEAD` ; secret JWT toujours codé en dur (`application.properties:23`) ; frontend resté en `0.0.0`. |
| `docs/db_schema.md:1-9` | 1 seule table `users` (`id`, `password`, `username`) | **8 entités `@Entity`** réelles (`users` à 7 colonnes, `wallets`, `user_stats`, `pixels`, `slots`, `upgrades`, `brush`, `colors`). |
| `docs/ARCHITECTURE.md:38,45-46` | Mentionne `.env` de prod ; protocoles WS limités à `/app/place` et `/topic/board` | `.env` absent (ignoré) ; 5 destinations STOMP réelles : `/app/place`, `/app/place-brush`, `/topic/board`, `/topic/scoreboard`, `/topic/stats/{username}`. |
| `docs/cad.md:1,7,14-51,64` | Titre `...(V2)test`, grille `50x50`, frontend **JSP**, ferme clicker, contiguïté, siège, ambassades, drones sentinelles, marché noir, cataclysmes | Grille `100x100` (`config.yml:3`), **0 fichier JSP** (Vue 3 + TS), Clicker = carte ville logistique (12 slots, 15 upgrades YAML), toutes les mécaniques avancées absentes du code. |
| `CODE_OF_CONDUCT.md:61-63` | Contributor Covenant v2.0 | Contact de signalement laissé vide (`...responsible for enforcement at\n.`). |
| `LICENSE:634-655` | GNU GPL v3.0 | Placeholders `<year>` et `<name of author>` non remplis. |
| `frontend/rplace-client/README.md` | Template générique `create-vue` (42 lignes) | Aucune information spécifique au projet. |
| `backend/updateDiagramDB.sh:4,8,11` | Écrit dans `${PWD}/docs` | Génère `backend/docs/db_schema.md` (inexistant) plutôt que `docs/db_schema.md`. |

---

## 4. Vulnérabilités de sécurité & Problèmes de configuration

### 4.1 Backend & Infrastructure
1. **[CRITIQUE] Mass Assignment & Prise de contrôle de compte sur `POST /api/auth/register`** — `AuthController.java:81-91` & `User.java:27-28` : reçoit directement `@RequestBody User user` sans forcer `user.setId(null)` ni passer par un DTO. Envoyer `"id": 1` avec un nouveau `username` contourne `findByUsername` (`:85`) et exécute `merge()` en BDD, écrasant le compte d'ID `1`. De plus `User.password` n'a pas `@JsonIgnore`.
2. **[CRITIQUE] Anti-triche désactivé / Injection arbitraire de monnaie sur `POST /api/user/clicker/sync`** — `ClickerService.java:143-151` & `ClickerController.java:44` : `calculateMaxPossibleGain(...)` est commenté et remplacé par `long maxPossible = 1_000_000_000_000L;` (`:144`, soit `1,2 × 10^12` autorisés par requête). `ClickerController.java:44` (`amount > 0 || clicks > 0 || parcels > 0`) n'interdit pas un `amount` négatif si `clicks > 0`.
3. **[CRITIQUE] Secret JWT et identifiants BDD codés en dur** — `application.properties:23` (`app.jwtSecret=${APP_JWT_SECRET:6XibCXmINtznZPzVklzlOXm134KruJJPye9KrYFtEbi}`), `application.properties:3-4` (`user`/`user`), `connectdb.sh:3`, `updateDiagramDB.sh:10`. Permet de forger des JWT si `APP_JWT_SECRET` n'est pas surchargé.
4. **[ÉLEVÉ] Fuite des JWT en clair dans les logs** — `AuthChannelInterceptor.java:36` (`log.info("WebSocket connecter avec l'entete: {}", authHeader)`) écrit l'en-tête `Authorization: Bearer ...` en console et dans `./logs/test-logger.log` (`logback-spring.xml:17,40`).
5. **[ÉLEVÉ] Authentification WebSocket STOMP non bloquante** — `SecurityConfig.java:57` (`permitAll()` sur `/ws/**`) + `AuthChannelInterceptor.java:34-55` : en cas de trame `CONNECT` sans token ou JWT invalide, l'intercepteur logue l'erreur (`:50`) mais retourne quand même `message` (`:55`) sans rejeter la session. Aucun contrôle sur `SUBSCRIBE` (tout client anonyme peut écouter `/topic/stats/{username}`).
6. **[ÉLEVÉ] Contournement boutiques couleurs/pinceaux & DoS verrouillage BDD sur WS** — `PixelService.java:47-132` & `PixelWSController.java:33-46` : aucune vérification contre `ColorRepository` ni format hex (`:118`), aucune vérification contre `BrushRepository`, aucune limite de taille/géométrie sur `requests`. Envoyer `[(0,0), (99,99)]` déclenche `findAllInAreaWithLock(0, 99, 0, 99)` (`:73`) et verrouille `PESSIMISTIC_WRITE` toutes les lignes de `pixels` (10 000 lignes).
7. **[ÉLEVÉ] Origines CORS et WebSocket figées sur `localhost:5173`** — `SecurityConfig.java:72`, `WebSocketConfig.java:27,32` : impossible de déployer sur un domaine distant sans recompiler le backend.
8. **[MOYEN] Profil sans vérification du mot de passe actuel & absence de validation/rate-limit** — `UserController.java:41-44` (`PUT /api/user/profile` accepte tout changement de mot de passe sans l'ancien, avec sentinelle `"********"`), pas de `spring-boot-starter-validation`, pas de rate-limit sur `/api/auth/*`.
9. **[MOYEN] Exposition infra** — `docker-compose.yml:21` injecte `DB_ROOT_PASSWORD` dans le conteneur Java `server` via `env_file: .env`, et `:15` publie `3306:3306` sur `0.0.0.0`.

### 4.2 Frontend
10. **[ÉLEVÉ] Token JWT en `localStorage` sans gestion `401`/`403`** — `src/stores/auth.ts:6,13`, `src/plugins/axios.ts:15-32`, `src/scripts/app.ts:44-57` : un token expiré laisse l'UI dans un état authentifié cassé ; 18 appels Axios passent manuellement `Authorization` en doublon de l'intercepteur global (`axios.ts:7-13`).
11. **[MOYEN] Sentinelle `'********'` envoyée sur `PUT /api/user/profile`** — `src/scripts/auth.ts:95,105-109`, `src/components/Register.vue:24-29`.
12. **[MOYEN] Autorité client sur gains/prix & `username` non encodé** — `src/stores/clicker/game.ts:38-44`, `src/stores/rplace.ts:246`, `src/stores/rplace/brushPanel.ts:25-34`, `src/stores/stats.ts:35,53` (absence d'`encodeURIComponent`).

---

## 5. Bugs fonctionnels, intégrité des données & dette technique

### 5.1 Bugs critiques et élevés
- **Flood HTTP 20 POST/s par slot boosté (Frontend)** : `src/stores/clicker/upgradeStore.ts:262,290-301` appelle `mapStore.spawnParcel(slot.slotIndex)` toutes les `50 ms` tant que `slot.parcelPresent === false`, sans verrou *in-flight*.
- **Double exécution complète de `useApp()` (Frontend)** : invoqué à la fois dans `App.vue:115` et `Profile.vue` (`src/scripts/common/profileLogic.ts:13`), doublant `/api/user/me`, `/api/config/clicker`, `/api/config/tips`, l'écran de chargement et le watcher auth.
- **Race condition sur `syncToBackend()` (Frontend)** : `src/stores/clicker/game.ts:27-55` sans verrou d'exécution concurrente -> double crédit serveur et compteurs locaux négatifs possibles.
- **Contamination inter-utilisateurs au `logout()` (Frontend)** : `src/stores/auth.ts:21-26`, `src/stores/clicker/deliveryStore.ts:38-55` ne nettoient ni les `setTimeout(10000)` en vol, ni `pendingSync`, ni les autres stores.
- **Upgrade `WORKER` gratuite à l'infini (Backend)** : `upgrades/worker.yml:3` définit `basePrice: 0` ; `0 * 1.15^level == 0` (`ClickerService.java:80`).
- **Contrainte `Slot` possiblement cassée + unicité manquante (Backend)** : `Slot.java:12-14` référence la colonne `"slotIndex"` alors que le champ `:33` sans `@Column(name=...)` est mappé en `slot_index` (`NON VÉRIFIÉ` à l'exécution) ; aucune contrainte d'unicité ni index sur `pixels(x, y)` (`Pixel.java:10`), `brush(user_id, brush_upgrade)` (`Brush.java:10`), `colors(user_id, color_code)` (`Color.java:10`).
- **Tempête N+1 SQL & double broadcast `/topic/scoreboard` (Backend)** : `ScoreboardService.java:58-90` exécute 4+ requêtes SQL par utilisateur à chaque `pushScoreboard()`, appelé en synchrone depuis les transactions de `PixelService`, `ClickerService`, `BrushService`, `SlotService`. `PixelService.java:143` émet `{"type":"refresh"}` (non traité par `rplace.ts:121` qui n'attend que `'full'`/`'record'`), suivi de `{"type":"full"}` (`:150`).
- **Incohérences transactionnelles et comptables (Backend)** :
  - `SlotService.getSlots()` (`:41`) auto-invoque `@Transactional(REQUIRES_NEW) initializeSlotsForUser()` (`:48`) sur `this` (proxy Spring contourné).
  - `AuthController.registerUser` (`:81-105`) fait 4 écritures sans `@Transactional`.
  - `SlotService.unlockSlot` (`:69-105`) oublie `userStatsService.addMoneySpent` ; `ColorService.buyColor` (`:25-51`) oublie `scoreboardService.pushScoreboard()`.
  - `PixelService.java:105-112` incrémente `timesOverwritten` si un joueur s'auto-écrase, sauve `previousUser.getWallet()` sans verrou, et `WalletRepository.decrementMoneys` (`clearAutomatically=true`, `:28`) vide le contexte Hibernate juste avant `pixelRepository.saveAll` (`:141`).
- **Faux passage hors-ligne lors de la reconnexion STOMP (Frontend)** `[RÉSOLU — 2026-12-01]` : `App.vue:140-142` passe désormais par `rplaceStore.disconnectWebSocket()` (`isIntentionalDisconnect`), `rplace.ts` ne rapporte plus d'échec serveur sur `onStompError` (purge la session et coupe STOMP si rejet avant `onConnect`), `fetchConfig()` est dédupliqué (`configPromise`), et `SecurityConfig.java` renvoie HTTP `401` via `HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)` (testé dans `AuthSecurityTest`).
- **Ouvriers comptés comme clics manuels (Frontend)** : `upgradeStore.ts:283` -> `gameStore.addWeight()` (`game.ts:22-25`) incrémente `pendingClicks`.
- **Solde du profil désynchronisé (Frontend)** : `Profile.vue:22,35` lit `moneys` depuis `scoreboardStore` (`0` si non chargé) au lieu de `gameStore.money`.

### 5.2 Bugs moyens, dette technique et qualité
- **Exceptions non gérées (`500`) (Backend)** : aucun `@RestControllerAdvice` ; `Map.of` avec valeur potentiellement nulle (`AuthController:69-74`, `UserController:87-92`), `.toUpperCase()` sans garde NPE (`ColorService:27`, `ClickerService:69`, `SlotService:118`), unboxing `Integer` (`MapController:31,40,51,65,73,81`).
- **Logs & perf démarrage (Backend)** : `show-sql=true` (`application.properties:9`) + `logback-spring.xml:40` en `TRACE` + `DatabaseInitService.init()` insérant 10 000 `Pixel` en `GenerationType.IDENTITY` (pas de batching JDBC).
- **JWT config fragile (Backend)** : `JwtUtils.jwtExpirationMs` en `int` (`:22`, déborde > 24,8 j) et `.getBytes()` sans `StandardCharsets.UTF_8` (`:25`).
- **Risque build prod & TypeScript (Frontend)** : résolution dynamique `new URL(\`../../assets/building/${spriteName}\`, import.meta.url)` (`mapSlot.ts:105`, `upgradePanel.ts:123`) sans extension statique (`NON VÉRIFIÉ`), 8 imports `.ts` explicites (`brushToggle.ts:2` + 7 `.vue`), `JSON.parse` sans `try/catch` (`auth.ts:7`, `rplace.ts:116,122`, `stats.ts:75`).
- **Bugs UI/UX (Frontend)** : `autoBonus` partiellement cassé (`upgradeStore.ts:67,293` vs `upgradePanel.ts:175-177` clé `slot_X` vs `ID`), clic hors-limites Y et pinceau taille 0 (`rplaceBoard.ts:237-264`), stats non chargées au boot si déjà connecté (`App.vue:134-138` sans `immediate: true`), `startCooldown` sans `clearInterval` (`rplace.ts:214-222`), `Rules.vue:85` indique 10 s au lieu de 4 s (`SPAWN_INTERVAL_MS = 4000`), case « Se souvenir de moi » et « Mot de passe oublié ? » factices (`Register.vue:105-110`), fuites `requestAnimationFrame` (`carSprite.ts:33-75`) et `window` listeners (`colorPalette.ts:54-55`, `MapSlot.vue:155-157`).
- **Code mort & divers** :
  - Backend : dépendances inutilisées (`UserController:52`, `ClickerController:21`, `ScoreboardService:25`), nombreux imports morts, warning `unchecked` `GameConfigService.java`, endpoint debug `/ws` sans SockJS commenté (`WebSocketConfig.java:30-32`).
  - Frontend : 7 fichiers morts (`assets/base.css`, `styles/profile.css`, `styles/clicker/inventoryBar.css`, `scripts/clicker.ts`, `scripts/profile.ts`, `scripts/clicker/cityMap.ts`, `scripts/clicker/clickerLayout.ts`) + 2 images inutilisées (`public/local/FondTemp*.png`), ~45 `console.*`, `index.html:2` `<html lang="">`, CSS invalide `main.css:23,27`, IDs SVG dupliqués (`MapSlot.vue:31,36`, `UpgradePanel.vue:47`), `vite-plugin-vue-devtools` actif sans garde (`vite.config.ts:11`).

---

## 6. Couverture de tests & Outillage qualité

- **Tests automatisés : `0 %` sur tout le dépôt**.
  - Backend : `backend/rplaceserv/src/test/` **inexistant** (malgré `spring-boot-starter-test` dans `pom.xml:37-41`).
  - Frontend : aucun framework de test (`Vitest`/`Jest`/`Playwright`/`Cypress`), aucun script `test` dans `package.json`, aucun fichier `*.test.*` / `*.spec.*`.
- **Linting / Formatage / CI** : aucun linter/formatter (pas de Checkstyle, ESLint, Prettier, `.editorconfig`), aucun workflow GitHub Actions de build/test.

---

## 7. Matrice priorisée des blocages pour le déploiement (`P0 / P1 / P2`)

### P0 — Bloquants critiques (déploiement impossible ou vulnérable par conception)

| ID | Blocage | Preuves exactes |
|---|---|---|
| `P0-1` `[RÉSOLU — 2026-12-01 — 7768a4a]` | **Origines CORS / WebSocket hardcodées sur `localhost:5173` & config prod Frontend** | `SecurityConfig.java`, `WebSocketConfig.java` et `application.properties` externalisent `APP_CORS_ALLOWED_ORIGINS` ; `.withSockJS()` supprimé (WS natif `/ws` conservé) ; `frontend/rplace-client/src/config/env.ts` sécurise l'absence de `VITE_API_URL`/`VITE_WS_URL` (fallback dev / origin prod). |
| `P0-2` `[RÉSOLU — 2026-12-01 — 7768a4a]` | **Infrastructure Docker non autonome et fragile** | `backend/rplaceserv/Dockerfile` passé en multi-stage (`maven:3.9.9-eclipse-temurin-17` -> `eclipse-temurin:17-jre-jammy`, user non-root `appuser`) ; `backend/docker-compose.yml` utilise `build: ./rplaceserv`, fige `mariadb:11.4` avec `healthcheck.sh`, restreint `3306` à `127.0.0.1:3306:3306`, ajoute `restart: unless-stopped` et supprime `env_file: .env` (`DB_ROOT_PASSWORD` n'est plus injecté dans `server`). Build Docker et démarrage isolé contre `mariadb:11.4` validés. |
| `P0-3` `[RÉSOLU — 2026-12-01 — cdb9e81]` | **Failles de sécurité critiques exploitables dès exposition** | `AuthController` utilise `RegisterRequest`/`LoginRequest` et `User.password` porte `@JsonIgnore` ; `ClickerService`/`ClickerController` réactivent `calculateMaxPossibleGain(...)` et rejettent les valeurs négatives ; `application.properties` supprime la valeur par défaut JWT (`APP_JWT_SECRET` requis, `JwtUtils` en `long` + `UTF-8` + `@PostConstruct`) ; `AuthChannelInterceptor` supprime le log du JWT, rejette `CONNECT` sans/avec mauvais JWT et restreint `SUBSCRIBE /topic/stats/{username}` ; `PixelService` vérifie format hex, possession couleur/pinceau et bloque les zones surdimensionnées (wrap horizontal géré) ; `UserController.updateProfile` exige `currentPassword` (sentinelle `'********'` supprimée). |
| `P0-4` | **Branche divergente `origin/deploy` (`db14d05`) non réconciliée** | `git rev-list --left-right --count main...origin/deploy` = `6 7` (déclarée obsolète le `2026-11-29` ; suppression distante à valider par l'équipe). |
| `P0-5` `[RÉSOLU — 2026-12-01 — 7768a4a]` | **Build et Type-Check Frontend validés, sprites dynamiques corrigés** | `npm ci`, `npm run type-check` et `npm run build` passent localement ; 8 imports `.ts` explicites retirés ; `src/scripts/clicker/buildingSprites.ts` utilise `import.meta.glob` et les 15 sprites `src/assets/building/*.png` sont présents dans `dist/assets/`. |

### P1 — Haute priorité (stabilité, intégrité des données, workflow équipe 3 devs)

| ID | Blocage / Risque | Preuves exactes |
|---|---|---|
| `P1-1` `[RÉSOLU — 2026-12-01 — 374e8d6]` | **Tempêtes de requêtes & saturation** | Frontend : verrou *in-flight* `spawningSlots` dans `upgradeStore.ts`. Backend : `ScoreboardService.getScoreboardEntries()` passe en requêtes batch (`findAll()` + `PixelRepository.findPixelStatsByUser()`) et double broadcast `{"type":"refresh"}` supprimé de `PixelService`. |
| `P1-2` `[ATTÉNUÉ — 2026-12-01 — 374e8d6]` | **Configuration Spring/BDD adaptée à la production (migrations Flyway/Liquibase non ajoutées)** | `show-sql`/`format_sql` désactivés par défaut (`SPRING_JPA_SHOW_SQL:false`), `logback-spring.xml` configurable via `APP_LOG_LEVEL:-INFO`, `mariadb:11.4`, contraintes d'unicité JPA ajoutées sur `pixels(x,y)`, `slots(user_id, slot_index)`, `brush(user_id, brush_upgrade)`, `colors(user_id, color_code)`, et `GET /actuator/health` exposé (`spring-boot-starter-actuator`). Reste : Flyway/Liquibase si gestion de schéma versionné requise. |
| `P1-3` `[RÉSOLU — 2026-11-29 — commit 2a78512 + protection main]` | **Absence de CI/CD et de gouvernance Git pour 3 développeurs** | `GitlabAutoPush.yml` supprimé ; `.github/workflows/ci.yml`, `PULL_REQUEST_TEMPLATE.md`, `ISSUE_TEMPLATE/*`, squelette `CODEOWNERS` et `CONTRIBUTING.md` committés (`2a78512`) ; 1er run CI réussi ([`46280186391`](https://github.com/babycrashdev/m1_dwa/actions/runs/46280186391) : `Backend (Java 17 / Maven)` + `Frontend (Node 22 / Vue + Vite)`) ; protection de branche `main` activée via `gh api` (PR obligatoire avec 1 approbation min., status checks stricts requis, force-pushes et suppression bloqués). Restent optionnels : suppression secret `GITLAB_TOKEN`, complétion `CODEOWNERS`, ajout `mvnw`. |
| `P1-4` `[RÉSOLU — 2026-12-01 — 374e8d6 & d4674ad]` | **Bugs fonctionnels majeurs & couverture de tests backend** | `upgrades/worker.yml` (`basePrice: 15`), suppression double `useApp()` dans `profileLogic.ts`, verrou `isSyncing` dans `game.ts`, nettoyage timers/stores dans `deliveryStore.ts`/`auth.ts`, gestion `401`/`403` dans `axios.ts`, solde live `gameStore.money` dans `profileLogic.ts`, `@RestControllerAdvice` (`GlobalExceptionHandler`), correctifs transactionnels (`AuthController.registerUser` `@Transactional`, `SlotService`, `ColorService`, `PixelService` `saveAllAndFlush` avant `decrementMoneys` + pas de `timesOverwritten` en auto-écrasement). Backend : `21` tests JUnit 5/Mockito passent (`mvn -B verify`). Tests frontend absents (`0 %`). |

### P2 — Priorité moyenne/basse (refactoring, DX, documentation, durcissement avancé)

| ID | Sujet | Preuves exactes |
|---|---|---|
| `P2-1` | **Refonte complète de la documentation** | `README.md`, `CONTRIBUTING.md`, `CHANGELOG.md` (183 commits de retard), `docs/ARCHITECTURE.md`, `docs/db_schema.md`, archivage `docs/cad.md`, `CODE_OF_CONDUCT.md:61-63`, `frontend/rplace-client/README.md`. |
| `P2-2` | **Qualité, refactoring & dette technique** | ESLint/Prettier/Checkstyle, couche `services/` Axios, `vue-router`, suppression fichiers/imports morts et `console.log`, fix `autoBonus`/clics workers/`Profile.vue` solde/listeners/CSS/SVG, alignement versions (`pom.xml` vs `package.json`) et tags Git, nettoyage `.withSockJS()` inutile tout en conservant `/ws` natif (`WebSocketConfig.java:30-32`). |
| `P2-3` | **Durcissement sécurité avancé & scripts utilitaires** | Cookies `HttpOnly` pour JWT, `@Valid` (Bean Validation), rate-limiting `/api/auth/*`, vérification ancien mot de passe (`UserController.java:41-44`), autorité serveur clicker, modernisation `connectdb.sh`/`updateDiagramDB.sh`. |
