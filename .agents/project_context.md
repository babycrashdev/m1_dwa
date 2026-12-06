# Contexte Technique de Référence — `m1_dwa` (*RplaceClicker*)

> **Dernière mise à jour** : `2026-12-06` (**Paliers 1 & 2 + Équipes/Chat** fusionnés sur `feat/palier-2-batiments` avec `origin/main` : biomes déterministes, Capitales, contiguïté 4-voisins, structures `3×3`/`5×5`/`7×7` & siège, synergies Clicker, Équipes `/api/teams/**` et Chat global STOMP `/app/chat` / `/topic/chat`).

---

## 1. Identité, Provenance & État Git (Baseline `2026-11-20`)

| Propriété | Valeur vérifiée | Preuve / Source |
|---|---|---|
| Dépôt distant (`origin`) | `https://github.com/babycrashdev/m1_dwa.git` (fetch/push) | `git remote -v` |
| Workflow CI GitHub | `CI` (`push`/`pull_request` sur `main` : `backend` Java 17 / `mvn -B verify` + `frontend` Node 22 / `type-check` + `build-only` + `deploy-frontend` sur `push` `main` via `cloudflare/wrangler-action@v3` avec `wranglerVersion: '4.170.0'`) ; `GitlabAutoPush.yml` supprimé le `2026-11-29` | `.github/workflows/ci.yml` |
| Branche de référence | `main` (synchronisée avec `origin/main` et `origin/HEAD`) | `git status --short --branch` |
| Commit de référence (`HEAD`) | `3e9e678575fc06124ce142882eeb47987f428a2d` (`3e9e678`) | `git show -s HEAD` |
| Date & Auteur `HEAD` | `2026-05-18 01:04:50 +0200` — `Damien <babycrash.dev@gmail.com>` | `git show -s HEAD` |
| Objet `HEAD` | `Merge pull request #52 from babycrashdev/dev-damien` | `git show -s HEAD` |
| Nombre de commits | `236` sur `main` / `243` toutes branches (premier : `29d9584`, `2026-03-08`) | `git rev-list --count HEAD` / `--all` |
| Tags Git | Aucun (`0` tag) | `git tag -l` |
| Version déclarée Backend | `0.2.0` (`m1dwa-server-0.2.0.jar`) | `backend/rplaceserv/pom.xml:13`, `backend/docker-compose.yml:25` |
| Version déclarée Changelog | `0.2.0` (`2026-04-20`, en retard de **183 commits** sur `HEAD`) | `CHANGELOG.md:3`, `git rev-list --count 2b0fd49..HEAD` |
| Version déclarée Frontend | `0.0.0` | `frontend/rplace-client/package.json:3` |
| Licence | GNU General Public License v3.0 (texte FSF générique sans auteurs renseignés) | `LICENSE:1-2,634-655` |
| Contributeurs (3 réels) | Damien Lacaton (136 commits, 2 noms), Titouan Charrier (60 commits, 2 identités), Lukas Bouzom (47 commits, 2 emails) | `git shortlog -sne --all` |
| Branches locales / distantes | `dev-damien` (`a613686`, entièrement mergée dans `main`), **`origin/deploy` (`db14d05`, 7 commits divergents NON mergés dans `main`)** | `git branch -vv -a`, `git rev-list --left-right --count main...origin/deploy` (`6 7`) |

> **Attention branche `origin/deploy` (`db14d05`)** : contient 7 commits absents de `main`, dont `4ebb7b8` (`feat: ajout de la config de deploy`, modifiant `backend/docker-compose.yml`, `SecurityConfig.java`, `WebSocketConfig.java`, `frontend/rplace-client/vite.config.ts`, `package-lock.json` + ajout `CorsConfig.java`), `3529c16` (`fix: websocket missing intercept`) et `48c1b48` (`fix: scoreboard pas affiché pour user pas connécté`).

---

## 2. Stack technique vérifiée

### 2.1 Backend (`backend/rplaceserv/pom.xml`)

| Composant | Version déclarée / résolue | Référence |
|---|---|---|
| Artefact Maven | `com.example:m1dwa-server:0.2.0` (packaging `jar`) | `pom.xml:11-15` |
| Parent Spring Boot | `3.2.3` (Spring Framework `6.1.4`, Tomcat Embed `10.1.19`) | `pom.xml:5-10`, `mvn dependency:tree` |
| Java cible / local | Cible `<java.version>17</java.version>` ; local OpenJDK `21.0.7` LTS + Maven `3.9.9` (`mvnw` absent) | `pom.xml:17`, `java -version`, `mvn -version` |
| Persistance JPA | `spring-boot-starter-data-jpa` (`Hibernate ORM 6.4.4.Final`, `HikariCP 5.0.1`) | `pom.xml:20-23`, `mvn dependency:tree` |
| Driver BDD | `org.mariadb.jdbc:mariadb-java-client:3.3.3` (`runtime`) | `pom.xml:28-32` |
| Web & Sécurité | `spring-boot-starter-web`, `spring-boot-starter-security` (`6.2.2`), `spring-boot-starter-websocket` (STOMP) | `pom.xml:24-27,33-36,47-50` |
| JWT | `io.jsonwebtoken:jjwt-{api,impl,jackson}:0.12.5` | `pom.xml:51-67` |
| Outils & Config | `org.projectlombok:lombok` (`1.18.30`, `optional=true`), `SnakeYAML 2.2`, `Jackson 2.15.4`, `Logback 1.4.14` | `pom.xml:42-46,72-96`, `mvn dependency:tree` |
| Test | `spring-boot-starter-test` (`JUnit 5.10.2`, `Mockito 5.7.0`, `AssertJ 3.24.2`) — **12 classes / 98 tests** (`AuthSecurityTest`, `BiomeGeneratorTest`, `ChatServiceTest`, `ChatWSControllerTest`, `ClickerAntiCheatTest`, `PixelSecurityTest`, `StructureSchedulerAndSynergyTest`, `StructureServiceTest`, `TeamControllerAndSecurityTest`, `TeamServiceTest`, `TerritoryRulesTest`, `WebSocketSecurityTest`) | `pom.xml:37-41`, `src/test/java/com/example/m1dwa/` |
| Actuator | `spring-boot-starter-actuator` (`GET /actuator/health` public, `show-details=never`) | `pom.xml`, `application.properties`, `SecurityConfig.java` |
| Absents notables | `spring-boot-starter-validation`, Flyway/Liquibase, H2, OpenAPI/Swagger | `pom.xml` |

### 2.2 Frontend (`frontend/rplace-client/package.json` & `package-lock.json`)

| Composant | Plage (`package.json`) | Verrouillé (`package-lock.json`) | Référence |
|---|---|---|---|
| Runtime Node requis / local | `^20.19.0 \|\| >=22.12.0` ; local `node v24.21.0`, `npm 11.19.0` | — | `package.json:30-32`, `node -v`, `npm -v` |
| Framework UI | `vue ^3.5.29` | `3.5.30` | `package.json:17` |
| Store d'état | `pinia ^3.0.4` | `3.0.4` | `package.json:16` |
| Client HTTP & STOMP | `axios ^1.13.6`, `@stomp/stompjs ^7.3.0` | `1.16.0`, `7.3.0` | `package.json:14-15` |
| Bundler & TypeScript | `vite ^7.3.1`, `@vitejs/plugin-vue ^6.0.4`, `typescript ~5.9.3`, `vue-tsc ^3.2.5` | `7.3.2`, `6.0.4`, `5.9.3`, `3.2.5` | `package.json:22,25-26,28` |
| DevTools & Scripts | `vite-plugin-vue-devtools ^8.0.6`, `npm-run-all2 ^8.0.4`, `@vue/tsconfig ^0.8.1`, `@tsconfig/node24 ^24.0.4`, `@types/node ^24.11.0` | `8.0.7`, `8.0.4`, `0.8.1`, `24.0.4`, `24.12.0` | `package.json:20-24,27` |
| Absents notables | `vue-router`, framework CSS/UI (CSS vanilla dans `src/styles/`), ESLint, Prettier, Vitest/Jest/Playwright/Cypress, `Dockerfile`, config Nginx | `find frontend`, `package.json` |

### 2.3 Base de données & Infrastructure (`backend/docker-compose.yml`)

| Composant | Configuration vérifiée | Référence |
|---|---|---|
| Base de données | Image `mariadb:11.4` (`container_name: rplaceclicker_db`, `restart: unless-stopped`, `healthcheck.sh`, port `"127.0.0.1:3306:3306"`), volume `rplace_db_data:/var/lib/mysql` | `backend/docker-compose.yml` |
| Serveur Backend | Build multi-stage `build: ./rplaceserv` (`container_name: rplaceclicker_serv`, `restart: unless-stopped`, `depends_on: database: service_healthy`), variables injectées explicitement (sans `env_file`) | `backend/docker-compose.yml`, `backend/rplaceserv/Dockerfile` |
| `Dockerfile` | Multi-stage `maven:3.9.9-eclipse-temurin-17` -> `eclipse-temurin:17-jre-jammy` avec utilisateur non-root `appuser` | `backend/rplaceserv/Dockerfile` |
| Outils locaux Docker | Docker Desktop `29.1.3` / Compose `v2.40.3` actif ; build `backend-server` et test isolé `mariadb:11.4` validés le `2026-12-01` | `docker info`, `docker compose build` |

---

## 3. Architecture applicative réelle

### 3.1 Vue d'ensemble
Application web hybride combinant :
1. **Grille collaborative `r/place` (Palier 1 — Carte à Biomes, Capitales & Territoires Contigus)** (`gridSize: 100`, `biomeSeed: 42`, soit 10 000 pixels avec biome déterministe `PLAINE`/`FORET`/`DESERT`/`GLACE`/`MONTAGNE`/`MER` générés par `BiomeGenerator` dans `DatabaseInitService`, `backend/rplaceserv/src/main/resources/config.yml`). Règles : pose initiale d'une Capitale (`1 pixel`, rayon de Tchebychev `> 10` par rapport aux Capitales existantes), expansion par contiguïté 4-voisins (sans wrap sur les bords `[0, gridSize - 1]`), protection des Capitales ennemies, multiplicateurs de coût biome (`MONTAGNE ×2`, `MER ×3`, autres `×1`), cooldown de 1 s, prix de base (`initialPrice: 10`, `+5` par écrasement), achat de pinceaux et de couleurs pastel, pipette et scoreboard temps réel. *(Mise en prod Palier 1 : arrêter le backend, exécuter `TRUNCATE TABLE pixels;` via `backend/scripts/reset_pixels_palier1.sql`, puis redémarrer.)*
2. **Jeu incrémental `Clicker` & Bâtiments déployables (Palier 2)** : 12 slots de carte (`config.yml:9-12`), 7 bâtiments (`BUILDING` avec `size`, `maxHp`, `effectRadius` dans `upgrades/*.yml`) + 8 livreurs/ouvriers (`WORKER`) configurés dans `src/main/resources/upgrades/*.yml`, génération de colis/drones, déploiement des bâtiments en structures `3×3`/`5×5`/`7×7` sur `r/place` (`StructureService`), boucle de siège/régénération/auto-expansion toutes les 60 s (`StructureScheduler`) et synergies croisées (coût pixels, cooldown, colis `+10 %` par `ENTREPOT`).

### 3.2 Backend Spring Boot (`backend/rplaceserv/src/main/java/com/example/m1dwa/`)
- **55 classes Java** réparties en : `M1DwaApplication` (1), `config/` (9), `controller/` (10 : 9 REST + 1 WS STOMP), `dto/` (8), `model/` (9 : 8 `@Entity` + POJO `GameTip`), `repository/` (8), `service/` (10).
- **19 fichiers de ressources** (`src/main/resources/`) : `application.properties`, `config.yml`, `tips.yml`, `logback-spring.xml`, et `upgrades/*.yml` (15 fichiers : `affaires`, `carrossier`, `concession`, `deliverer`, `drone`, `entrepot`, `expedition`, `factory`, `garage`, `hyperloop`, `robot`, `teleporter`, `truck`, `worker`, `zeppelin`).
- **Sécurité** (`SecurityConfig.java:30-80`) : Spring Security stateless + `BCryptPasswordEncoder` + `JwtAuthenticationFilter` (`Authorization: Bearer <token>`) ; rôle unique `"ROLE_USER"` (`CustomUserDetailsService.java:28`).

### 3.3 Modèle de données réel (11 tables `@Entity` vs 1 seule documentée dans `docs/db_schema.md`)

| Table | Entité (`model/`) | Colonnes clés & relations | Référence |
|---|---|---|---|
| `users` | `User` | `id` (PK), `username` (UK), `password`, `age`, `country`, `lastPixelPlacedAt`, `lastClickerSyncAt`, `team_id` (FK -> `teams.id`), `teamJoinedAt` ; `@OneToOne` `wallet`, `userStats` ; `@ManyToOne` `team` | `User.java` |
| `wallets` | `Wallet` | `id` (PK), `user_id` (FK), `moneys`, `pixelRecordSeconds` | `Wallet.java:9-33` |
| `user_stats` | `UserStats` | `id` (PK), `user_id` (FK), 8 compteurs (`totalPixelsPlaced`, `timesOverwritten`, `totalClicks`, `totalParcelsGenerated`, `totalMoneyGenerated`, `totalMoneySpent`, `mostExpensivePixelPrice`, `totalGameTimeSeconds`) | `UserStats.java:9-55` |
| `pixels` | `Pixel` | `id` (PK), `x`, `y` (UK `(x,y)`), `color`, `lastModifiedAt`, `price` (défaut `10`), `user_id` (`lastModifiedBy`, index `idx_pixels_user_id`), `biome` (`Biome` enum string, défaut `PLAINE`), `is_capital` (`boolean`, défaut `false`) | `Pixel.java`, `Biome.java` |
| `slots` | `Slot` | `id` (PK), `user_id` (FK), `slotIndex`, `unlocked`, `buildingType`, `lastBoostAt`, `lastAutoBonusAt`, `parcelPresent`, `broken` (`boolean`, défaut `false`) | `Slot.java` |
| `structures` | `Structure` | `id` (PK), `owner` (`user_id` FK), `slot` (`slot_id` FK unique nullable), `buildingType`, `x`, `y`, `size`, `hp`, `maxHp`, `lastTickAt`, `regenToggle` | `Structure.java` |
| `upgrades` | `Upgrade` | `id` (PK), `user_id` (FK), `type`, `level`, `efficiencyLevel`, `productionLevel` ; UK `(user_id, type)` | `Upgrade.java:9-41` |
| `brush` | `Brush` | `id` (PK), `user_id` (FK), `brushUpgrade` (`varchar(20)`) | `Brush.java:9-34` |
| `colors` | `Color` | `id` (PK), `user_id` (FK), `colorCode` (`varchar(7)`) | `Color.java:9-34` |
| `teams` | `Team` | `id` (PK), `name` (UK, `varchar(30)`), `leader_id` (FK UK -> `users.id`), `createdAt` ; `@OneToMany` `members` (max 10) | `Team.java:13-41` |
| `team_invitations` | `TeamInvitation` | `id` (PK), `team_id` (FK -> `teams.id`), `invited_user_id` (FK -> `users.id`), `invited_by_id` (FK -> `users.id`), `status` (`PENDING`/`ACCEPTED`/`DECLINED`/`CANCELLED`), `createdAt` | `TeamInvitation.java:10-45` |

### 3.4 Surface API REST & WebSocket STOMP

- **Endpoints REST publics** (`SecurityConfig.java:53-69`) :
  - `POST /api/auth/login`, `POST /api/auth/register` (`AuthController.java:55-105`)
  - `GET /api/pixels` (`PixelController.java:23-27`), `GET /api/rplace/structures` (`StructureController.java`), `GET /api/scoreboard` (`ScoreboardController.java:21-24`)
  - `GET /api/config/{rplace,clicker,tips}` (`ConfigController.java:23-44`)
  - `GET /api/user/{username}/stats` (`UserController.java:60-67`)
- **Endpoints REST authentifiés** (`SecurityConfig.java:68`) :
  - `GET /api/user/me` (inclut `team: { id, name, role } | null`), `PUT /api/user/profile` (`UserController.java`)
  - `GET /api/user/rplace/brushes/owned`, `POST /api/user/rplace/brushes/buy` (`BrushController.java:18-36`)
  - `GET /api/user/rplace/colors/owned`, `POST /api/user/rplace/colors/buy` (`ColorController.java:18-38`)
  - `GET /api/user/clicker/state`, `POST /api/user/clicker/upgrade`, `POST /api/user/clicker/sync` (`ClickerController.java:23-48`)
  - `GET /api/user/clicker/map`, `POST /api/user/clicker/map/{unlock,place,boost,boost-all,destroy,repair,parcel-spawned,parcel-collected}` (`MapController.java`)
  - `POST /api/rplace/structures/deploy` (`StructureController.java`)
  - **Équipes (`TeamController.java`)** :
    - `POST /api/teams` (création, coût `500` moneys), `GET /api/teams` (liste agrégée), `GET /api/teams/me` (`200` ou `204`), `GET /api/teams/{teamId}`
    - `PUT /api/teams/{teamId}/name`, `DELETE /api/teams/{teamId}` (dissolution), `POST /api/teams/leave`
    - `DELETE /api/teams/{teamId}/members/{username}` (expulsion), `POST /api/teams/{teamId}/transfer-leadership`
    - `POST /api/teams/{teamId}/invitations`, `GET /api/teams/{teamId}/invitations`, `DELETE /api/teams/{teamId}/invitations/{invitationId}`
    - `GET /api/teams/invitations`, `POST /api/teams/invitations/{invitationId}/accept`, `POST /api/teams/invitations/{invitationId}/decline`
- **WebSocket STOMP** (`WebSocketConfig.java:24-46`, `AuthChannelInterceptor.java`, `PixelWSController.java`, `ChatWSController.java`) :
  - Handshake : `/ws` exposé **uniquement en WebSocket natif brut** (SockJS supprimé, utilisé par `@stomp/stompjs`, `frontend/rplace-client/src/stores/rplace.ts`), authentification JWT obligatoire sur `CONNECT` ; `SEND` restreint aux destinations `/app/**` authentifiées.
  - Publications client (`/app/*`) : `/app/place`, `/app/place-brush`, `/app/chat`.
  - Souscriptions serveur (`/topic/*`, `/user/queue/*`) : `/topic/board`, `/topic/structures`, `/topic/scoreboard`, `/topic/stats/{username}`, `/topic/errors/{username}` (restreints à l'utilisateur courant dans `AuthChannelInterceptor`), `/topic/chat`, `/user/queue/chat-errors` (retours d'erreur privés du chat ; accès direct `/queue/*` interdit).

### 3.5 Frontend Vue 3 (`frontend/rplace-client/src/`)
- **108 fichiers dans `src/`** : `main.ts`, `App.vue`, `plugins/axios.ts`, 20 assets, 23 composants `.vue` (`Clicker`, `RPlace`, `Register`, `Rules` + `clicker/*`, `common/*`, `rplace/*`), 13 stores Pinia (`app`, `auth`, `rplace`, `stats` + `clicker/*`, `common/*`, `rplace/*`), 24 scripts `.ts`, 25 feuilles CSS.
- **Navigation sans routeur** : état `currentView: ref<'grid' | 'clicker'>('grid')` et `showAuth` dans `src/stores/app.ts:5-13`.
- **Persistance client** : uniquement 2 clés `localStorage` : `'token'` (JWT en clair) et `'user'` (JSON profil, `src/stores/auth.ts:6-26`). `sessionStorage` et cookies non utilisés.

---

## 4. Arborescence clé du dépôt

```text
m1_dwa/
├── .agents/                          # Base de connaissances partagée (créée le 2026-11-20)
├── .github/
│   ├── CODEOWNERS                    # Squelette commenté à compléter par les 3 devs
│   ├── PULL_REQUEST_TEMPLATE.md      # Checklist PR vers main
│   ├── ISSUE_TEMPLATE/               # config.yml, bug_report.yml, feature_request.yml
│   └── workflows/ci.yml              # CI Backend (Java 17/Maven) + Frontend (Node 22/Vite)
├── .gitignore                        # Ignore .agent/ (singulier), target/, node_modules/, .env, rplacedb/
├── .gitattributes                    # * text=auto
├── .antigravityignore                # Exclusions tokens (.bmad/*, node_modules/, dist/, target/)
├── README.md / CHANGELOG.md / CONTRIBUTING.md / CODE_OF_CONDUCT.md / LICENSE / Rapport_Projet_DWA.pdf
├── docs/                             # ARCHITECTURE.md, cad.md, db_schema.md (largement obsolètes)
├── backend/
│   ├── docker-compose.yml            # Services database (mariadb:latest) + server (JRE 17 + bind JAR)
│   ├── .env.example                  # Modèle de 7 variables (.env absent)
│   ├── connectdb.sh                  # Client usql codé en dur (user:user)
│   ├── updateDiagramDB.sh            # Podman mermerd vers ${PWD}/docs (user:user)
│   └── rplaceserv/
│       ├── pom.xml                   # Spring Boot 3.2.3 / Java 17 / v0.2.0 (sans mvnw, sans src/test/)
│       ├── Dockerfile                # Mono-stage (non utilisé par docker-compose.yml)
│       ├── .dockerignore
│       └── src/main/{java/com/example/m1dwa/,resources/}
└── frontend/
    └── rplace-client/                # 122 fichiers (node_modules/ et dist/ absents)
        ├── package.json / package-lock.json / vite.config.ts / tsconfig*.json / index.html / env.d.ts
        ├── .env.example              # VITE_API_URL, VITE_WS_URL (.env absent)
        ├── .gitignore                # Ignore dist, node_modules, .env, .env.*
        ├── public/                   # logo.ico, local/FondTemp{,2}.png
        └── src/                      # plugins/, assets/, components/, stores/, scripts/, styles/
```

---

## 5. Ports & Services

| Service | Port exposé / écoute | Protocole | Source |
|---|---|---|---|
| Frontend dev server (Vite) | `5173` (défaut Vite ; autorisé CORS/WS backend) | HTTP | `SecurityConfig.java:72`, `WebSocketConfig.java:27,32` |
| Backend Spring Boot (`rplaceclicker_server`) | `8080` (`"8080:8080"`) | HTTP + WS/STOMP (`/ws`) | `application.properties:13`, `docker-compose.yml:23` |
| Base de données MariaDB (`rplaceclicker_db`) | `3306` (`"3306:3306"` sur `0.0.0.0`) | MySQL/MariaDB TCP | `docker-compose.yml:15`, `application.properties:2` |

---

## 6. Variables d'environnement

### 6.1 Backend (`backend/.env.example` -> `backend/.env` actuellement ABSENT)

| Variable `.env` (`backend/.env.example`) | Exemple dans `.env.example` | Variable Spring cible (`docker-compose.yml` / `application.properties`) | Valeur fallback en Java |
|---|---|---|---|
| `DB_ROOT_PASSWORD` | `root` (`:3`) | `MARIADB_ROOT_PASSWORD` (`docker-compose.yml:7`) *(aussi injecté dans `server` via `env_file`)* | — |
| `DB_NAME` | `rplacedb` (`:6`) | `MARIADB_DATABASE` (`docker-compose.yml:8`) | — |
| `DB_USER` | `user` (`:9`) | `MARIADB_USER` & `SPRING_DATASOURCE_USERNAME` (`:9,29`) | `user` (`application.properties:3`) |
| `DB_PASSWORD` | `user` (`:12`) | `MARIADB_PASSWORD` & `SPRING_DATASOURCE_PASSWORD` (`:10,30`) | `user` (`application.properties:4`) |
| `DB_URL` | `jdbc:mariadb://database:3306/rplacedb` (`:16`) | `SPRING_DATASOURCE_URL` (`:28`) | `jdbc:mariadb://localhost:3306/rplacedb` (`application.properties:2`) |
| `JWT_SECRET` | `votre_super_cle_secrete_...` (`:22`) | `APP_JWT_SECRET` (`:33`) | **Aucun fallback** (`application.properties:23` ; >= 32 octets requis au démarrage) |
| `JWT_EXPIRATION` | `86400000` (`:25`) | `APP_JWT_EXPIRATION` (`:34`) | `86400000` (`application.properties:24`) |
| `APP_CORS_ALLOWED_ORIGINS` | `http://localhost:5173,http://127.0.0.1:5173` | `app.cors.allowed-origins` | `http://localhost:5173,http://127.0.0.1:5173` |
| `SPRING_JPA_SHOW_SQL` | — | `spring.jpa.show-sql` | `false` (`application.properties:9`) |
| `SPRING_JPA_FORMAT_SQL` | — | `spring.jpa.properties.hibernate.format_sql` | `false` (`application.properties:10`) |
| `APP_LOG_LEVEL` | — | Logger `com.example.m1dwa` (`logback-spring.xml`) | `INFO` (`logback-spring.xml:40`) |

### 6.2 Frontend (`frontend/rplace-client/.env.example` -> `.env` actuellement ABSENT)

| Variable (`env.d.ts:3-6`) | Exemple (`.env.example:2,5`) | Usage & Fallback (`src/config/env.ts`) |
|---|---|---|
| `VITE_API_URL` | `http://localhost:8080` | Préfixe des appels Axios REST — fallback dev `http://localhost:8080`, prod `window.location.origin`. |
| `VITE_WS_URL` | `ws://localhost:8080/ws` | `brokerURL` STOMP dans `src/stores/rplace.ts` — fallback dev `ws://localhost:8080/ws`, prod `ws(s)://host/ws`. |

---

## 7. Commandes exactes de build, exécution et tests

| Cible | Action | Commande exacte | Statut au `2026-12-06` & Notes |
|---|---|---|---|
| Backend | Compiler (+ test-compile) | `cd backend/rplaceserv && mvn -B test-compile` (avec JDK 17) | **PASS** (exit `0`, 89 classes source compilées release 17, 12 classes de test). |
| Backend | Lancer les tests & verify | `cd backend/rplaceserv && mvn -B verify` (avec JDK 17) | **PASS** (exit `0` — `Tests run: 98, Failures: 0, Errors: 0, Skipped: 0`). |
| Backend | Packager le JAR | `cd backend/rplaceserv && mvn clean package` | Inclus dans `mvn -B verify` et dans le `Dockerfile` multi-stage. |
| Infra | Build & lancer BDD + Backend Docker | `cp backend/.env.example backend/.env && cd backend && docker compose up -d --build` | **PASS** (`docker compose build` et démarrage isolé contre `mariadb:11.4` validés le `2026-12-01`). |
| Frontend | Installer dépendances | `cd frontend/rplace-client && npm ci` | **PASS** (exit `0`, 185 packages installés). |
| Frontend | Configurer env & dev server | `cp frontend/rplace-client/.env.example frontend/rplace-client/.env && cd frontend/rplace-client && npm run dev` | Port `5173`. |
| Frontend | Vérifier types TS / Build prod | `cd frontend/rplace-client && npm run type-check && npm run build-only` | **PASS** (exit `0`, 209 modules transformés, assets `dist/` générés). |
| Frontend | Preview build | `cd frontend/rplace-client && npm run preview` | Non exécuté localement. |
| Lint / Tests Front | Lint ou tests unitaires/E2E | *(aucun script dans `package.json:6-12`)* | **Inexistant**. |
| Scripts DB | Connexion / Diagramme ER | `backend/connectdb.sh` (`usql`) ; `backend/updateDiagramDB.sh` (`podman`) | **`NON VÉRIFIÉ`** (`usql` et `podman` absents sur l'hôte). |

---

## 8. Architecture de déploiement cible (Cloudflare Workers + Cloudflare Tunnel)

> **Statut en ligne** : **`EN ATTENTE DNS (babycrash.fr Active sur Cloudflare)`** — toute la configuration et la CI/CD sont prêtes sur la branche `deploy` ; la validation en ligne reste à exécuter après activation de la zone DNS `babycrash.fr`.

| Brique | Mécanisme | Configuration / Cible | Référence |
|---|---|---|---|
| **Frontend Prod** | Cloudflare Workers (**Static Assets**, `directory: "./dist"`, `not_found_handling: "single-page-application"`, `custom_domain: true`) | `https://rplace.babycrash.fr` | [`frontend/rplace-client/wrangler.jsonc`](https://github.com/babycrashdev/m1_dwa/blob/main/frontend/rplace-client/wrangler.jsonc) |
| **Déploiement continu** | Job `deploy-frontend` (`Deploy Frontend (Cloudflare Workers)`), `needs: [backend, frontend]`, `if: github.event_name == 'push' && github.ref == 'refs/heads/main'` | Build Vite (`VITE_API_URL=https://api-rplace.babycrash.fr/`, `VITE_WS_URL=wss://api-rplace.babycrash.fr/ws`) + `cloudflare/wrangler-action@v3` (`wranglerVersion: '4.170.0'`, `CLOUDFLARE_API_TOKEN`, `CLOUDFLARE_ACCOUNT_ID`) | [`.github/workflows/ci.yml`](https://github.com/babycrashdev/m1_dwa/blob/main/.github/workflows/ci.yml) |
| **Backend local exposé** | Spring Boot sur `http://localhost:8080/` exposé par **Cloudflare Tunnel** (`cloudflared`) | `https://api-rplace.babycrash.fr` (REST + WebSocket natif `wss://api-rplace.babycrash.fr/ws`) | [`docs/DEPLOY_CLOUDFLARE.md`](https://github.com/babycrashdev/m1_dwa/blob/main/docs/DEPLOY_CLOUDFLARE.md) |
| **Variables Backend Prod** | `backend/.env` local (non commité, ignoré par `.gitignore:23`) | `APP_CORS_ALLOWED_ORIGINS=https://rplace.babycrash.fr,http://localhost:5173`, `DB_URL=jdbc:mariadb://[REDACTED_PROD_DB_HOST]:3306/[REDACTED_PROD_DB_NAME]` | `.gitignore:23`, `backend/docker-compose.yml:29-36` |
| **Exclusions Git** | Artefacts locaux Wrangler et secrets tunnel/env jamais versionnés | `.wrangler/` ignoré dans `.gitignore` et `frontend/rplace-client/.gitignore` ; `~/.cloudared/` hors dépôt | `.gitignore`, `frontend/rplace-client/.gitignore` |
