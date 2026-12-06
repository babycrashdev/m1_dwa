# `m1_dwa` — *RplaceClicker* (Projet intégré M2 IA)

[![CI](https://github.com/babycrashdev/m1_dwa/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/babycrashdev/m1_dwa/actions/workflows/ci.yml)

Application web multijoueur temps réel combinant une grille collaborative façon **`r/place`** (territoires contigus, biomes, capitales, structures déployables et chat en direct) et un jeu incrémental **`CookieClicker`** (carte logistique à 12 emplacements, livreurs et synergies).

Ce dépôt correspond à la reprise et l'évolution du projet **`m1_dwa`** dans le cadre de l'UE **M2 — IA avancée pour le développement logiciel** (*Collaboration humain–IA en génie logiciel*).

- **Dépôt GitHub (public)** : https://github.com/babycrashdev/m1_dwa
- **Application en ligne** : https://rplace.babycrash.fr *(Frontend Cloudflare Workers + API `https://api-rplace.babycrash.fr`)*
- **Version / Tag de remise** : `rendu-final`

---

## 1. Provenance & Version de référence

| Élément | Valeur exacte |
|---|---|
| **Projet d'origine** | `m1_dwa` (*RplaceClicker*, projet de Développement Web Avancé M1) |
| **Commit de référence pré-M2** | [`3e9e678575fc06124ce142882eeb47987f428a2d`](https://github.com/babycrashdev/m1_dwa/commit/3e9e678575fc06124ce142882eeb47987f428a2d) (`3e9e678`, `2026-05-18`, *Merge PR #52*) |
| **Périmètre des travaux M2** | Audit, sécurisation P0/P1, stabilisation, tests automatisés, CI/CD, déploiement Cloudflare, Paliers 1 & 2, Équipes & Chat temps réel |

### Principales contributions réalisées en M2 (par rapport à `3e9e678`)
- **Sécurisation & Durcissement (`P0` / `P1`)** :
  - Suppression du secret JWT codé en dur (`APP_JWT_SECRET` obligatoire au démarrage), validation stricte `CONNECT` / `SUBSCRIBE` / `SEND` STOMP (`AuthChannelInterceptor`), suppression des tokens dans les logs.
  - Remplacement de l'entité `User` exposée à l'inscription par des DTO (`RegisterRequest`, `LoginRequest`), `@JsonIgnore` sur `User.password`, vérification du mot de passe courant sur `PUT /api/user/profile`.
  - Réactivation et durcissement de l'anti-triche Clicker (`ClickerService` avec cycles discrets et token bucket), validation hexadécimale / possession couleur & pinceau / anti-DoS sur `PixelService`, `@RestControllerAdvice` (`GlobalExceptionHandler`).
  - Externalisation CORS/WebSocket (`APP_CORS_ALLOWED_ORIGINS`) et suppression de SockJS au profit du WebSocket natif `/ws`.
- **Stabilisation, Performance & Tests** :
  - Suppression des requêtes N+1 (`ScoreboardService`), correction du flood HTTP `parcel-spawned`, correction du deadlock `REQUIRES_NEW` à l'inscription (`SlotService`), correction de la boucle de reconnexion STOMP sur `401`, correction de l'alignement Canvas des frontières.
  - Création de la suite de tests backend : **12 classes / 98 tests** JUnit 5 & Mockito (`mvn -B verify`).
- **Infrastructure, CI/CD & Déploiement** :
  - `Dockerfile` backend multi-stage non-root, `docker-compose.yml` autonome (`mariadb:11.4`, `healthcheck.sh`, port `3306` restreint à `127.0.0.1`).
  - Workflow GitHub Actions [`.github/workflows/ci.yml`](.github/workflows/ci.yml) (`Backend (Java 17 / Maven)`, `Frontend (Node 22 / Vue + Vite)`, `Deploy Frontend (Cloudflare Workers)`), templates PR/Issues et protection de branche `main`.
  - Configuration Cloudflare Workers Static Assets ([`frontend/rplace-client/wrangler.jsonc`](frontend/rplace-client/wrangler.jsonc)) et documentation Cloudflare Tunnel ([`docs/DEPLOY_CLOUDFLARE.md`](docs/DEPLOY_CLOUDFLARE.md)).
- **Évolutions fonctionnelles** :
  - **Palier 1 (Biomes, Capitales & Territoires)** : grille `100×100` déterministe à 6 biomes (`BiomeGenerator`), pose de Capitale (rayon de Tchebychev `> 10`), expansion par contiguïté 4-voisins, protection des Capitales ennemies, multiplicateurs de coût (`MONTAGNE ×2`, `MER ×3`), feedback d'erreur WebSocket `/topic/errors/{username}`.
  - **Palier 2 (Structures déployables, Siège & Synergies)** : déploiement de bâtiments `3×3` / `5×5` / `7×7` sur `r/place` (`StructureService`), scheduler 60 s de siège/destruction/régénération/auto-expansion (`StructureScheduler`), réparation de slot à `50 %`, synergies Clicker/Pixel (`ENTREPOT`, `GARAGE`, `CARROSSIER`, `AFFAIRES`, `CONCESSION`, `EXPEDITION`).
  - **Équipes & Chat global** : API `/api/teams/**` (création, invitations, transfert de leadership, dissolution) et chat temps réel STOMP (`/app/chat`, `/topic/chat`).

---

## 2. Architecture & Stack technique

| Couche | Technologies vérifiées | Emplacement |
|---|---|---|
| **Frontend** | Vue `3.5`, TypeScript `~5.9`, Pinia `3.0`, Vite `7.3`, Axios, `@stomp/stompjs` `7.3`, Canvas HTML5 | [`frontend/rplace-client/`](frontend/rplace-client/) |
| **Backend** | Java `17`, Spring Boot `3.2.3`, Spring Security + JWT (`jjwt 0.12.5`), Spring Data JPA, WebSocket/STOMP, Actuator | [`backend/rplaceserv/`](backend/rplaceserv/) |
| **Base de données** | MariaDB `11.4` (`11` tables `@Entity`) | [`backend/docker-compose.yml`](backend/docker-compose.yml) |
| **CI/CD & Prod** | GitHub Actions, Docker Compose, Cloudflare Workers (Static Assets) + Cloudflare Tunnel (`cloudflared`) | [`.github/workflows/ci.yml`](.github/workflows/ci.yml) |

```mermaid
graph LR
  U[Navigateur Vue 3 / Pinia] -->|HTTPS REST + WSS STOMP /ws| API[Spring Boot 3.2 / Java 17 :8080]
  API -->|JDBC / JPA| DB[(MariaDB 11.4 :3306)]
```

---

## 3. Installation, Lancement & Vérification

### Prérequis
- **Java 17** (ex. Eclipse Temurin / OpenJDK 17 ; requis par `pom.xml` et Lombok `1.18.30`)
- **Apache Maven `3.9+`**
- **Node.js `^20.19.0 || >=22.12.0`** et **npm**
- **Docker & Docker Compose** (pour MariaDB `11.4` / lancement conteneurisé)

### Variables d'environnement (modèles fournis sans secret)
Créer les fichiers `.env` locaux à partir des modèles (ils sont ignorés par `.gitignore`) :

1. **Backend** (`backend/.env` depuis [`backend/.env.example`](backend/.env.example)) :
   ```bash
   cp backend/.env.example backend/.env
   ```
   Variables clés à renseigner localement :
   - `DB_ROOT_PASSWORD`, `DB_NAME`, `DB_USER`, `DB_PASSWORD`, `DB_URL`
   - `JWT_SECRET` : chaîne secrète aléatoire d'au moins **32 caractères** (aucun fallback par défaut)
   - `APP_CORS_ALLOWED_ORIGINS=http://localhost:5173,http://127.0.0.1:5173`

2. **Frontend** (`frontend/rplace-client/.env` depuis [`frontend/rplace-client/.env.example`](frontend/rplace-client/.env.example)) :
   ```bash
   cp frontend/rplace-client/.env.example frontend/rplace-client/.env
   ```
   Variables : `VITE_API_URL=http://localhost:8080`, `VITE_WS_URL=ws://localhost:8080/ws`.

### Lancer l'application en local

#### Option A — Stack complète via Docker Compose (BDD + Backend) + Vite dev
```bash
# 1. Démarrer MariaDB 11.4 et le backend Spring Boot (build multi-stage)
cd backend
docker compose up -d --build

# 2. Démarrer le client Frontend Vue 3 (dans un autre terminal)
cd frontend/rplace-client
npm ci
npm run dev
```
- Frontend local : `http://localhost:5173`
- API Backend : `http://localhost:8080`
- Santé Backend (Actuator) : `GET http://localhost:8080/actuator/health`

*(Note : en cas de réutilisation d'une ancienne base pré-Palier 1, voir [`backend/scripts/reset_pixels_palier1.sql`](backend/scripts/reset_pixels_palier1.sql).)*

### Exécuter les vérifications automatisées (comme en CI)

- **Tests & packaging Backend (Java 17)** :
  ```bash
  cd backend/rplaceserv
  mvn -B verify
  ```
  *Résultat attendu et vérifié sur `main` : `Tests run: 98, Failures: 0, Errors: 0, Skipped: 0` (`12` classes de tests JUnit 5 / Mockito), `BUILD SUCCESS`.*

- **Vérification de types & build production Frontend** :
  ```bash
  cd frontend/rplace-client
  npm ci
  npm run type-check
  npm run build-only
  ```
  *Résultat attendu et vérifié sur `main` : `vue-tsc --build` exit `0`, `vite build` (`209` modules transformés) générant `dist/`.*

---

## 4. Organisation du dépôt & Livrables M2

```text
m1_dwa/
├── .agents/                          # Base de connaissances partagée (contexte, audit, notes)
├── .github/                          # CI/CD (ci.yml), templates PR/Issue, CODEOWNERS
├── backend/
│   ├── docker-compose.yml            # MariaDB 11.4 + Backend multi-stage
│   ├── .env.example                  # Modèle de configuration backend
│   ├── scripts/                      # Scripts SQL utilitaires (ex. reset_pixels_palier1.sql)
│   └── rplaceserv/                   # Code source Spring Boot + 12 classes de tests (98 tests)
├── frontend/
│   └── rplace-client/                # Code source Vue 3 / Pinia / TS + wrangler.jsonc
├── docs/
│   ├── IA_Damien/                    # Traces IA complètes de Damien (8 sessions + README d'index)
│   ├── IA_titouan/                   # Documents IA de Titouan
│   ├── rapport_lukas/                # Rapport et traces IA de Lukas (équipes, chat, audit PR)
│   ├── DEPLOY_CLOUDFLARE.md          # Procédure de déploiement Cloudflare Workers & Tunnel
│   └── ...                           # Documentation historique M1 (ARCHITECTURE.md, db_schema.md, cad.md)
├── README.md                         # Ce fichier
├── Rapport_Projet_M2IA.pdf           # Rapport final M2 IA (3 pages PDF)
└── CONTRIBUTING.md                   # Guide de contribution et workflow PR
```

### Traces des interactions avec l'IA & Anonymisation
- Les traces complètes de collaboration humain–IA de Damien sont disponibles dans [`docs/IA_Damien/`](docs/IA_Damien/README.md) (`8` sessions couvrant l'audit initial, le pilotage d'architecture, l'exécution par lots/paliers, le débogage, les reviews de PR, la CI/CD, le déploiement et la QA locale).
- Conformément aux exigences du projet, **aucune sélection des seules réussites n'a été effectuée** (les erreurs, relances et impasses sont conservées).
- **Politique d'anonymisation** (dépôt public) : les informations sensibles (IP/nom de BDD de production, e-mail personnel, secrets JWT, UUID de tunnel Cloudflare et chemins machines locaux) ont été masquées par des marqueurs explicites (`[REDACTED_*]`, `<USER_HOME>`) et documentées dans [`docs/IA_Damien/README.md`](docs/IA_Damien/README.md).
- Les éléments de Titouan se trouvent dans [`docs/IA_titouan/`](docs/IA_titouan/titouan_tache.md).
- Les traces et notes de Lukas se trouvent dans [`docs/rapport_lukas/`](docs/rapport_lukas/rapport_partie_lukas.md) (`traces_lukas/` : système d'équipes, chat temps réel, audit PR et corrections).
- **Rapport final PDF (3 pages)** : [`Rapport_Projet_M2IA.pdf`](Rapport_Projet_M2IA.pdf).

---

## 5. Équipe & Contributions

Projet réalisé par :
- **Damien Lacaton** (`@babycrashdev`)
- **Titouan Charrier** (`@TitouanCharrier`)
- **Lukas Bouzom** (`@lukasbouzom`)

*(La répartition détaillée des contributions individuelles figure dans le rapport final PDF.)*
