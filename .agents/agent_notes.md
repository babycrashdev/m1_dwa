# Journal Partagé des Agents — `m1_dwa`

Journal chronologique et append-only des découvertes transverses, contraintes techniques, pièges et décisions d'architecture.  
**Règle** : ne pas supprimer l'historique utile. Respecter systématiquement le gabarit ci-dessous pour toute nouvelle entrée (cf. [`.agents/README.md`](https://github.com/babycrashdev/m1_dwa/blob/main/.agents/README.md)).

```markdown
### [YYYY-MM-DD] — Titre court
- **Date** : YYYY-MM-DD
- **Agent / Tâche** : <Nom de l'agent ou tâche>
- **Constat** : <Fait vérifié, sourcé `chemin:ligne` ou commande exacte>
- **Impact** : <Conséquence concrète pour les prochains agents / le déploiement / l'équipe>
- **Références / Action recommandée** *(optionnel)* : <Liens fichiers/lignes ou consigne>
```

---

## Notes transverses

### [2026-11-20] — `.agents/` n'est PAS ignoré par `.gitignore`
- **Date** : 2026-11-20
- **Agent / Tâche** : Orchestrateur — Audit initial baseline
- **Constat** : `git check-ignore -v .agents/` retourne le code `1` (sortie vide : non ignoré), alors que `git check-ignore -v .agent/` retourne `.gitignore:2:.agent/	.agent/` (code `0`). Seul `.agent/` au singulier est exclu dans `.gitignore:2` (`# BMAD Ignores`).
- **Impact** : Tout fichier créé dans `.agents/` apparaît en suivi Git (`?? .agents/`) et sera commité/partagé avec les 3 développeurs, ce qui est souhaitable pour une base de connaissances d'équipe (à ne pas modifier dans `.gitignore` sans décision explicite).
- **Références / Action recommandée** : Conserver `.agents/` versionné dans Git.

### [2026-11-20] — Piège critique WebSocket : l'endpoint `/ws` natif (sans SockJS) est utilisé en production par le frontend
- **Date** : 2026-11-20
- **Agent / Tâche** : Orchestrateur — Audit initial baseline
- **Constat** : `backend/rplaceserv/src/main/java/com/example/m1dwa/config/WebSocketConfig.java:30-32` enregistre `/ws` sans SockJS avec le commentaire trompeur `//sans SockJS pour des tests (à enlever plus tard)` juste après `registry.addEndpoint("/ws")...withSockJS()` (`:26-28`). Or le frontend (`frontend/rplace-client/package.json:14`, `src/stores/rplace.ts:110`) utilise `@stomp/stompjs` en WebSocket natif (`brokerURL: import.meta.env.VITE_WS_URL`) **sans `sockjs-client`**.
- **Impact** : Supprimer les lignes `:31-32` en suivant littéralement le commentaire Java casserait immédiatement toutes les connexions WebSocket temps réel du frontend.
- **Références / Action recommandée** : Conserver obligatoirement l'endpoint `/ws` natif (et plutôt supprimer `.withSockJS()` `:28` si inutile), après avoir externalisé `setAllowedOrigins(...)`.

### [2026-11-20] — Branche distante divergente `origin/deploy` (`db14d05`) non réconciliée avec `main`
- **Date** : 2026-11-20
- **Agent / Tâche** : Orchestrateur — Audit initial baseline
- **Constat** : `git rev-list --left-right --count main...origin/deploy` retourne `6	7` : `origin/deploy` (`db14d05`) contient 7 commits absents de `main@3e9e678`, dont `4ebb7b8` (`feat: ajout de la config de deploy`, modifiant `backend/docker-compose.yml`, `SecurityConfig.java`, `WebSocketConfig.java`, `frontend/rplace-client/vite.config.ts`, `package-lock.json` et ajoutant `CorsConfig.java`), `3529c16` (`fix: websocket missing intercept`) et `48c1b48` (`fix: scoreboard pas affiché pour user pas connécté`).
- **Impact** : Repartir sur le déploiement ou le CORS depuis `main` sans inspecter `origin/deploy` risque de réinventer des correctifs déjà tentés ou de créer de futurs conflits de fusion.
- **Références / Action recommandée** : Inspecter le diff `git diff main...origin/deploy`, cherry-pick ou archiver proprement ces commits avant de figer la configuration de déploiement sur `main`.

### [2026-11-20] — Workflow `.github/workflows/GitlabAutoPush.yml` incohérent et actif sur `main`
- **Date** : 2026-11-20
- **Agent / Tâche** : Orchestrateur — Audit initial baseline
- **Constat** : Seul workflow GitHub Actions du dépôt (`.github/workflows/GitlabAutoPush.yml:1-30`), déclenché à chaque `push` sur `main` et tout tag (`:3-6`). Sa ligne `:25` écrit les credentials `~/.git-credentials` pour `rplaceclicker_dev_web_2026.git` mais sa ligne `:26` ajoute le remote `gitlab` vers `DWA2026_DamienLacaton_TitouanCharrier_LukasBouzom.git`. Aucun workflow CI (build Maven, `npm run build`, tests) n'existe.
- **Impact** : Tout push ou merge sur `main` déclenche un job de miroir potentiellement en échec d'authentification vers l'ancien dépôt GitLab UPPA, sans aucune vérification CI de compilation/build.
- **Références / Action recommandée** : Arbitrer avec l'équipe le maintien ou la suppression de `GitlabAutoPush.yml` (et corriger `:25` si conservé) avant la mise en place de la CI/CD GitHub Actions.

### [2026-11-20] — Limites d'environnement lors de l'audit baseline (`NON VÉRIFIÉ`)
- **Date** : 2026-11-20
- **Agent / Tâche** : Orchestrateur — Audit initial baseline
- **Constat** : Lors de l'audit sur la machine hôte le `2026-11-20` : (1) daemon Docker arrêté (`docker info` -> exit `1`, socket `/var/run/docker.sock` absent) ; (2) `backend/.env` et `frontend/rplace-client/.env` absents ; (3) `frontend/rplace-client/node_modules/` absent ; (4) `podman` et `usql` absents (`exit 127`) ; (5) JDK local `21.0.7` (cible `pom.xml:17` = `17`), Maven `3.9.9` (`mvnw` absent), Node `v24.21.0`, npm `11.19.0`.
- **Impact** : Restent **`NON VÉRIFIÉ`** : démarrage MariaDB + Spring Boot via Docker Compose, contrainte DDL Hibernate sur `Slot` (`Slot.java:12-14` `slotIndex` vs `slot_index`), `npm run type-check` (8 imports `.ts` explicites) et `npm run build` (bundling Vite des sprites dynamiques `src/assets/building/*.png`).
- **Références / Action recommandée** : Lever en priorité ces vérifications dès l'installation des dépendances (`npm ci`), la création des `.env` et le démarrage du daemon Docker.

### [2026-11-20] — Désynchronisations Backend <-> Frontend critiques à connaître
- **Date** : 2026-11-20
- **Agent / Tâche** : Orchestrateur — Audit initial baseline
- **Constat** :
  1. `PixelService.java:143` publie `{"type":"refresh"}` sur `/topic/scoreboard` puis `:150` appelle `pushScoreboard()` (`{"type":"full",...}`), alors que le frontend (`src/stores/rplace.ts:121-130`) ne gère que `'full'` et `'record'`.
  2. `upgrades/worker.yml:3` a `basePrice: 0` (`ClickerService.java:80` -> gratuit à l'infini).
  3. `src/stores/clicker/upgradeStore.ts:262,290-301` appelle `POST /api/user/clicker/map/parcel-spawned` toutes les `50 ms` sans verrou *in-flight* tant que `parcelPresent === false`.
  4. `src/components/common/Profile.vue:22,35` affiche le solde depuis `scoreboardStore.entries` (`0` tant que non chargé) au lieu de `gameStore.money`.
  5. `src/scripts/auth.ts:95,105-109` préremplit et renvoie `'********'` à `PUT /api/user/profile` (filtré côté back par `UserController.java:42`).
- **Impact** : Risque de saturation HTTP/BDD en production (`parcel-spawned` + `ScoreboardService` N+1) et comportements incohérents côté joueur.
- **Références / Action recommandée** : Voir `P1-1` et `P1-4` dans [`.agents/audit_etat_actuel.md`](https://github.com/babycrashdev/m1_dwa/blob/main/.agents/audit_etat_actuel.md).

### [2026-11-20] — Documentation historique du dépôt fortement obsolète
- **Date** : 2026-11-20
- **Agent / Tâche** : Orchestrateur — Audit initial baseline
- **Constat** : `docs/db_schema.md` ne documente qu'1 table (`users`) sur 8 réelles ; `docs/cad.md` décrit un jeu `50x50` en `JSP` avec mécaniques absentes du code ; `CHANGELOG.md` est figé au `2026-04-20` (183 commits de retard sur `HEAD`) et affirme à tort l'externalisation complète des secrets (`:8`) ; `README.md:46-51` enchaîne deux `cd` invalides ; `CONTRIBUTING.md:9,15-16` cite `Node v18+` (au lieu de `^20.19.0 || >=22.12.0`) et ordonne `docker-compose up` avant `mvn clean package`.
- **Impact** : Un développeur ou agent suivant la doc historique échoue au démarrage ou travaille sur de fausses hypothèses architecturales.
- **Références / Action recommandée** : Toujours se référer à [`.agents/project_context.md`](https://github.com/babycrashdev/m1_dwa/blob/main/.agents/project_context.md) et au code source avant de mettre à jour la doc utilisateur (`P2-1`).

### [2026-11-29] — Mise en place CI GitHub Actions, gouvernance `.github/` et refonte `CONTRIBUTING.md`
- **Date** : 2026-11-29
- **Agent / Tâche** : Agent Spécialiste GitHub, Workflow Git & CI/CD — Initialisation gouvernance & CI
- **Constat** :
  1. `.github/workflows/GitlabAutoPush.yml` a été supprimé (miroir GitLab UPPA non conservé selon arbitrage utilisateur).
  2. Création de `.github/workflows/ci.yml` (`push` sur `main`, `pull_request` vers `main`, `workflow_dispatch`) avec deux jobs parallèles : `backend` (`Backend (Java 17 / Maven)` exécutant `mvn -B verify` dans `backend/rplaceserv`) et `frontend` (`Frontend (Node 22 / Vue + Vite)` exécutant `npm ci`, `npm run type-check`, `npm run build-only` dans `frontend/rplace-client` avec `VITE_API_URL` et `VITE_WS_URL` factices alignés sur `.env.example`).
  3. Création de `.github/PULL_REQUEST_TEMPLATE.md`, `.github/ISSUE_TEMPLATE/{config.yml,bug_report.yml,feature_request.yml}` et `.github/CODEOWNERS` (squelette commenté à compléter par les 3 développeurs).
  4. Refonte de `CONTRIBUTING.md` (prérequis Node `^20.19.0 || >=22.12.0`, ordre `mvn clean package` avant `docker compose up -d`, workflow PR sur `main`, commandes CI locales, tag final `rendu-final`).
  5. Vérifications locales : validation syntaxique YAML (`yaml.safe_load`) OK sur les 4 fichiers `.github/**/*.yml` ; `cd backend/rplaceserv && mvn -B verify` -> `BUILD SUCCESS` (exit `0`, 0 test car `src/test/` inexistant). Le job `frontend` reste `NON VÉRIFIÉ` localement (`node_modules/` absent) et sera validé au premier run GitHub Actions.
  6. Arbitrages Git consignés : `origin/deploy` est déclarée obsolète et `dev-damien` reste à traiter ultérieurement (PR/merge manquant). `README.md:1` contient encore le badge `GitlabAutoPush.yml` (hors périmètre de cette tâche).
- **Impact** : Toute PR vers `main` déclenchera automatiquement la vérification Maven et Vue/TypeScript/Vite. La protection de branche `main` et le nettoyage éventuel du secret `GITLAB_TOKEN` restent à configurer manuellement dans l'interface GitHub (GitHub CLI `gh` absent).
- **Références / Action recommandée** : Activer la protection de branche `main` dans GitHub Settings après le premier run CI afin de rendre obligatoires `Backend (Java 17 / Maven)` et `Frontend (Node 22 / Vue + Vite)`.

### [2026-11-29] — Validation du premier run CI et activation de la protection de branche `main`
- **Date** : 2026-11-29
- **Agent / Tâche** : Agent Spécialiste GitHub, Workflow Git & CI/CD — Protection de branche `main`
- **Constat** :
  1. Le commit `2a78512` (`config`) sur `main` a déclenché le 1er run GitHub Actions du workflow `CI` ([run `46280186391`](https://github.com/babycrashdev/m1_dwa/actions/runs/46280186391)), terminé en `success` sur les deux jobs : `Backend (Java 17 / Maven)` et `Frontend (Node 22 / Vue + Vite)` (`npm ci`, `npm run type-check`, `npm run build-only`).
  2. La protection de la branche `main` a été activée et vérifiée via `gh api repos/babycrashdev/m1_dwa/branches/main/protection` : PR obligatoire avant merge (`required_approving_review_count: 1`), status checks requis en mode strict (`strict: true`) sur `["Backend (Java 17 / Maven)", "Frontend (Node 22 / Vue + Vite)"]`, `allow_force_pushes: false`, `allow_deletions: false`, `enforce_admins: false`.
  3. Collaborateurs identifiés via `gh api repos/babycrashdev/m1_dwa/collaborators` : `babycrashdev` (`admin`), `TitouanCharrier` (`write`), `lukasbouzom` (`write`).
  4. Le secret `GITLAB_TOKEN` (`gh secret list`, créé `2026-03-09T14:25:49Z`) est toujours présent et `.github/CODEOWNERS` reste commenté (en attente de confirmation utilisateur).
- **Impact** : Toute intégration sur `main` passe désormais par une Pull Request approuvée par au moins 1 développeur avec les checks CI Backend et Frontend verts et à jour. La suppression directe et le force-push sur `main` sont bloqués.
- **Références / Action recommandée** : Confirmer la suppression du secret obsolète `GITLAB_TOKEN`, l'activation de `.github/CODEOWNERS` avec `@babycrashdev`, `@TitouanCharrier`, `@lukasbouzom`, puis ouvrir une PR pour commiter la mise à jour de `.agents/`.

### [2026-12-01] — Lots 1 à 4 : Sécurisation, Docker, Stabilisation & Tests backend sur `dev_damien`
- **Date** : 2026-12-01
- **Agent / Tâche** : Orchestrateur — Chantier Lots 2 -> 1 -> 3 -> 4 sur `dev_damien`
- **Constat** :
  1. Branche locale `dev-damien` supprimée et remplacée par `dev_damien` créée depuis `main` (`2a78512`).
  2. **Lot 2 (`7768a4a`)** : CORS/WS externalisés via `APP_CORS_ALLOWED_ORIGINS` (`SecurityConfig.java`, `WebSocketConfig.java`), `.withSockJS()` supprimé (WS natif `/ws` conservé), `frontend/rplace-client/src/config/env.ts` et `src/scripts/clicker/buildingSprites.ts` (`import.meta.glob`) créés, 8 imports `.ts` explicites retirés ; `Dockerfile` multi-stage et `docker-compose.yml` durci (`mariadb:11.4`, `healthcheck.sh`, `127.0.0.1:3306:3306`, sans `env_file`) ; `Slot.java` corrigé (`slot_index`). Vérifié : `npm ci`, `npm run type-check`, `npm run build` (15 sprites dans `dist/assets/`), `docker compose build` et démarrage isolé contre `mariadb:11.4` (`Started M1DwaApplication`, contrainte `UK` sur `slots(user_id, slot_index)` OK).
  3. **Lot 1 (`cdb9e81`)** : `RegisterRequest`/`LoginRequest` + `@JsonIgnore` sur `User.password` ; réactivation `calculateMaxPossibleGain(...)` et rejet valeurs négatives (`ClickerService`, `ClickerController`) ; suppression du secret JWT par défaut (`application.properties` exige `APP_JWT_SECRET`, `JwtUtils` en `long` + `UTF-8` + `@PostConstruct`) ; `AuthChannelInterceptor` sans log de token, rejetant `CONNECT` non authentifié et restreignant `/topic/stats/{username}` (et `rplace.ts` ne connecte plus STOMP sans token) ; validation hex/couleurs/pinceaux/zone anti-DoS (avec wrap horizontal) dans `PixelService` ; vérification `currentPassword` sur `PUT /api/user/profile` (sentinelle `'********'` supprimée).
  4. **Lot 3 (`374e8d6`)** : verrou `spawningSlots` dans `upgradeStore.ts`, `ScoreboardService` sans N+1, suppression broadcast `refresh`, `worker.yml` `basePrice: 15`, suppression double `useApp()` et solde live dans `profileLogic.ts`, verrou `isSyncing` dans `game.ts`, nettoyage timers/stores au `logout()`, gestion `401`/`403` dans `axios.ts`, `GlobalExceptionHandler` (`@RestControllerAdvice`), correctifs transactionnels (`AuthController.registerUser` `@Transactional`, `SlotService`, `ColorService`, `PixelService` `saveAllAndFlush` avant `decrementMoneys`), `show-sql=false`, `APP_LOG_LEVEL:-INFO`, index/unicité JPA (`Pixel`, `Brush`, `Color`), `/actuator/health`.
  5. **Lot 4 (`d4674ad`)** : ajout de 4 suites JUnit 5/Mockito (`AuthSecurityTest`, `ClickerAntiCheatTest`, `PixelSecurityTest`, `WebSocketSecurityTest`). `mvn -B test` et `mvn -B verify` avec `JAVA_HOME=C:\Program Files\Java\jdk-17.0.2` -> `Tests run: 21, Failures: 0, Errors: 0, Skipped: 0` (`BUILD SUCCESS`).
  6. **Piège environnement Windows** : le JDK 26 par défaut du poste échoue sur Lombok 1.18.30 (`TypeTag :: UNKNOWN`), alors que `C:\Program Files\Java\jdk-17.0.2` compile et passe `mvn -B verify` sans erreur.
- **Impact** : `APP_JWT_SECRET` (min. 32 caractères) est désormais **obligatoire** au démarrage de Spring Boot (`backend/.env` à renseigner en local et en prod).
- **Références / Action recommandée** : Renseigner `backend/.env` et `frontend/rplace-client/.env`, valider le nettoyage des branches distantes `origin/deploy` et `origin/dev-damien`, puis ouvrir une PR `dev_damien` -> `main`.

### [2026-12-01] — Débogage : boucle STOMP / faux hors-ligne sur JWT invalide, 403 au lieu de 401 et double `fetchConfig()`
- **Date** : 2026-12-01
- **Agent / Tâche** : Agent Spécialiste Diagnostic & Débogage — Diagnostic & correction console démarrage
- **Constat** :
  1. `backend/rplaceserv/src/main/java/com/example/m1dwa/config/SecurityConfig.java:52-66` ne définissait pas d'`authenticationEntryPoint` : sans JWT valide, Spring Security retournait `403 Forbidden` (via `Http403ForbiddenEntryPoint`) sur `GET /api/user/me`, empêchant l'intercepteur `frontend/rplace-client/src/plugins/axios.ts:32-38` (qui attend `401`) de purger le token invalide. Correction : `.exceptionHandling(ex -> ex.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))` + test `unauthenticatedOrInvalidJwtShouldReturn401ViaEntryPoint` dans `AuthSecurityTest.java`.
  2. `frontend/rplace-client/src/stores/rplace.ts` : en cas de rejet `CONNECT` STOMP par `AuthChannelInterceptor` (token expiré/invalide), `onStompError` appelait `serverStore.reportFailure()` et `onWebSocketClose` rappelait `reportFailure()` (2/2 échecs), basculant à tort en mode hors-ligne et bouclant toutes les 5 s entre `/api/config/tips` (`Serveur rétabli !`) et la reconnexion STOMP auto. Correction : `onStompError` ne signale plus de panne serveur ; si `!hasConnected`, il coupe le client (`disconnectWebSocket()`), purge la session (`authStore.logout()`) et ouvre la modale (`useAppStore().showAuth = true`) ; `onWebSocketClose` ignore les déconnexions intentionnelles (`isIntentionalDisconnect`, y compris depuis `App.vue:140-142`).
  3. `frontend/rplace-client/src/stores/rplace.ts:48-70` : `fetchConfig()` était appelé en concurrence (`app.ts` et `RPlace` / `rplace.ts`), causant un double log et une réinitialisation concurrente de `pixels`. Dédupliqué via une promesse partagée `configPromise`.
- **Impact** : Un JWT expiré/invalide en `localStorage` déclenche désormais un `401` propre sur `/api/user/me` et un arrêt immédiat de la reconnexion STOMP sans faux passage hors-ligne. `mvn -B verify` (`22` tests) et `npm run type-check && npm run build` passent ; le scénario runtime navigateur reste `NON VÉRIFIÉ` (serveurs arrêtés).
- **Références / Action recommandée** : `SecurityConfig.java`, `AuthSecurityTest.java`, `frontend/rplace-client/src/stores/rplace.ts`, `frontend/rplace-client/src/App.vue`.

### [2026-12-01] — Débogage CSS : déclaration invalide dans `@keyframes slideInRight` (`main.css`)
- **Date** : 2026-12-01
- **Agent / Tâche** : Agent Spécialiste Diagnostic & Débogage — Correction warning CSS console
- **Constat** : `frontend/rplace-client/src/styles/main.css:21-29` combinait illégalement `opacity()` dans la propriété `transform` (`transform: translateX(50px) opacity(0);` et `transform: translateX(0) opacity(1);`), provoquant le rejet de la déclaration par le navigateur. Corrigé en propriétés séparées `transform` et `opacity`.
- **Impact** : Suppression des avertissements CSS d'analyse dans la console navigateur ; `npm run build` (`vue-tsc --build` + `vite build`) passe avec exit `0`.
- **Références / Action recommandée** : `frontend/rplace-client/src/styles/main.css:21-31`. Si des `403` persistent sur `/api/user/*` après mise à jour de `SecurityConfig.java`, rebuilder/redémarrer le conteneur backend (`cd backend && docker compose up -d --build`).

### [2026-12-01] — Débogage : `Lock wait timeout exceeded` à l'inscription (`REQUIRES_NEW` dans `SlotService`)
- **Date** : 2026-12-01
- **Agent / Tâche** : Agent Spécialiste Diagnostic & Débogage — Auto-deadlock SQL sur `POST /api/auth/register`
- **Constat** : `AuthController.registerUser()` (`AuthController.java:89`, `@Transactional`) insère `User` (`:112`, verrou exclusif non commité sur `users`) puis appelle `slotService.initializeSlotsForUser(user)` (`:122`). Or `SlotService.java:49` portait `@Transactional(propagation = Propagation.REQUIRES_NEW)`, ouvrant une seconde transaction qui devait poser un verrou partagé FK `user_id` sur la ligne `users` verrouillée par la transaction parente suspendue -> blocage ~50 s puis `Lock wait timeout exceeded`. Correction : passage de `initializeSlotsForUser` à `@Transactional` (`Propagation.REQUIRED`) et ajout du test de non-régression `initializeSlotsForUserShouldNotUseRequiresNewPropagation` dans `AuthSecurityTest.java`.
- **Impact** : `POST /api/auth/register` s'exécute dans une transaction unique atomique sans auto-deadlock. `mvn -B verify` passe (`23` tests) ; le test d'inscription runtime contre MariaDB reste `NON VÉRIFIÉ` tant que le backend n'est pas reconstruit/relancé.
- **Références / Action recommandée** : `SlotService.java:48-51`, `AuthController.java:88-126`, `AuthSecurityTest.java`. Reconstruire/relancer le backend (`cd backend && docker compose up -d --build`) avant de retester l'inscription.

### [2026-12-01] — Mise en place du déploiement continu Cloudflare Workers Static Assets & préparation Cloudflare Tunnel (`deploy`)
- **Date** : 2026-12-01
- **Agent / Tâche** : Orchestrateur — Mise en place déploiement continu Cloudflare Workers + Tunnel sur branche `deploy` (depuis `dev_damien`)
- **Constat** :
  1. Création de [`frontend/rplace-client/wrangler.jsonc`](file:///d:/Documents/BaByDev/m1/m1_dwa/frontend/rplace-client/wrangler.jsonc) pour **Workers Static Assets** (`assets.directory: "./dist"`, `assets.not_found_handling: "single-page-application"`, domaine custom `rplace.babycrash.fr` via `routes` + `custom_domain: true`). `.wrangler/` ajouté dans `.gitignore` et `frontend/rplace-client/.gitignore`.
  2. Séparation stricte build/deploy dans [`.github/workflows/ci.yml`](file:///d:/Documents/BaByDev/m1/m1_dwa/.github/workflows/ci.yml) : les deux jobs existants `backend` (`Backend (Java 17 / Maven)`) et `frontend` (`Frontend (Node 22 / Vue + Vite)`) restent inchangés pour préserver la protection de branche `main` ; ajout du job `deploy-frontend` (`needs: [backend, frontend]`, `if: github.event_name == 'push' && github.ref == 'refs/heads/main'`) qui rebuilde avec `VITE_API_URL=https://api-rplace.babycrash.fr/` et `VITE_WS_URL=wss://api-rplace.babycrash.fr/ws` puis déploie via `cloudflare/wrangler-action@v3` (`CLOUDFLARE_API_TOKEN`, `CLOUDFLARE_ACCOUNT_ID`).
  3. `backend/.env` local (non commité, ignoré par `.gitignore:23`) mis à jour avec `APP_CORS_ALLOWED_ORIGINS=https://rplace.babycrash.fr,http://localhost:5173` et `DB_URL` pointant vers `[REDACTED_PROD_DB_HOST]:3306/[REDACTED_PROD_DB_NAME]` (aucun secret consigné).
  4. `cloudflared` est absent sur le poste local (`Get-Command cloudflared` vide) ; la procédure complète d'installation, création du tunnel `api-rplace.babycrash.fr` -> `http://localhost:8080/` et validation est documentée dans [`docs/DEPLOY_CLOUDFLARE.md`](file:///d:/Documents/BaByDev/m1/m1_dwa/docs/DEPLOY_CLOUDFLARE.md).
- **Impact** : Le pipeline est prêt pour déployer automatiquement le frontend sur `main` dès que les secrets GitHub Actions seront renseignés. Les tests en ligne de `rplace.babycrash.fr` et du tunnel `api-rplace.babycrash.fr` sont **`EN ATTENTE DNS (babycrash.fr Active sur Cloudflare)`**.
- **Références / Action recommandée** : Ajouter `CLOUDFLARE_API_TOKEN` et `CLOUDFLARE_ACCOUNT_ID` dans GitHub Secrets, installer et authentifier `cloudflared` puis valider `https://api-rplace.babycrash.fr/actuator/health` et `https://rplace.babycrash.fr` une fois `babycrash.fr` `Active` sur Cloudflare.

### [2026-12-01] — Épinglage de Wrangler `4.170.0` dans `.github/workflows/ci.yml` (`fix/wrangler-v4`)
- **Date** : 2026-12-01
- **Agent / Tâche** : Agent Spécialiste GitHub, Workflow Git & CI/CD — Branche `fix/wrangler-v4`
- **Constat** :
  1. Le run GitHub Actions [`46687040948`](https://github.com/babycrashdev/m1_dwa/actions/runs/46687040948) sur `main @ b405116` a échoué dans `deploy-frontend` (`Deploy Frontend (Cloudflare Workers)`) car `cloudflare/wrangler-action@v3` sans `wranglerVersion` installait `wrangler 3.90.0` par défaut, lequel échoue sur `frontend/rplace-client/wrangler.jsonc` (Workers Static Assets sans champ `main` : `Missing entry-point`).
  2. Ajout de `wranglerVersion: '4.170.0'` sous `with:` de `cloudflare/wrangler-action@v3` dans [`.github/workflows/ci.yml`](file:///d:/Documents/BaByDev/m1/m1_dwa/.github/workflows/ci.yml#L98-L105) sans modifier `frontend/rplace-client/package.json` ni les noms des jobs requis (`Backend (Java 17 / Maven)` et `Frontend (Node 22 / Vue + Vite)`).
  3. Validation locale par `yaml.safe_load` et assertions Python : syntaxe YAML valide, noms de jobs requis inchangés, `wranglerVersion == '4.170.0'`.
- **Impact** : Lors du prochain `push` sur `main` (après approbation et merge de la PR `fix/wrangler-v4 -> main`), `deploy-frontend` installera Wrangler `4.170.0` compatible avec Workers Static Assets. Comme `deploy-frontend` a pour condition `github.event_name == 'push' && github.ref == 'refs/heads/main'`, son exécution effective reste `NON VÉRIFIÉ` sur GitHub Actions jusqu'au merge sur `main`.
- **Références / Action recommandée** : Approuver et merger la PR `fix/wrangler-v4 -> main`, puis vérifier le run `CI` déclenché sur `main`.

### [2026-12-06] — Correctifs d'audit PR Équipes & Chat global (P0/P1/P2)
- **Date** : 2026-12-06
- **Agent / Tâche** : Correction post-audit de la PR Équipes (`/api/teams/**`) et Chat global STOMP (`main`, PR `#55`)
- **Constat** :
  1. **P0 STOMP `SEND`** : `AuthChannelInterceptor.java` vérifie désormais que la destination d'un frame `SEND` est non nulle et commence par `"/app/"` (sinon `AccessDeniedException`), empêchant l'injection directe vers `/topic/chat`, `/topic/board` ou `/queue/*` ; couvert par `WebSocketSecurityTest.java`.
  2. **P1 Concurrence & Requêtes BDD** : ajout des verrous `PESSIMISTIC_WRITE` (`UserRepository.findByUsernameWithLock`, `TeamRepository.findByIdWithLock`) avec ordre cohérent `User -> Team` dans `TeamService` (`createTeam`, `acceptInvitation`, `leaveTeam`, `disbandTeam`, plus verrou `Team` sur `invitePlayer`), passage de `listTeams()` en requête JPQL agrégée `GROUP BY` (`TeamRepository.findAllTeamSummaries`), et ajout de `@EntityGraph` sur `TeamInvitationRepository`.
  3. **P1 Exceptions & Chat** : suppression du catch-all `RuntimeException` dans `GlobalExceptionHandler` (les erreurs inattendues retombent en `500`), ajout des handlers `DataIntegrityViolationException -> 409` (message générique) et `MethodArgumentTypeMismatchException -> 400`. Dans `ChatService`, rejet des payloads bruts `> 512` caractères avant `normalizeContent()` et nettoyage périodique des entrées expirées de `lastMessageAtByUser`.
  4. **P1 Sécurité REST** : `TeamControllerAndSecurityTest` passe sur `@WebMvcTest` + `@Import(SecurityConfig.class, JwtAuthenticationFilter.class, GlobalExceptionHandler.class)` pour vérifier réellement la chaîne de sécurité `401` sur `/api/teams/me`.
  5. **P1/P2 Frontend & P2 Backend** : fermeture de `showTeamModal` à la déconnexion (`scripts/app.ts`), `unsubscribeFromChat()` dans `onWebSocketClose` (`stores/rplace.ts`), `sendMessage(): boolean` avec validation client et vidage conditionnel du brouillon (`stores/chat.ts`, `ChatPanel.vue`), confirmations sur actions irréversibles + état `loading` + touche `Escape` dans `TeamModal.vue`, `syncCurrentUser()` dans `teamStore.refreshAll()`, responsive `<= 1150px` sans chevauchement entre `.area-chat` et `.rplace-controls`, rejet des caractères de contrôle dans `TeamService.validateAndNormalizeName` et `.trim()` dans `kickMember`.
- **Impact** : Sécurité STOMP et concurrence BDD verrouillées, suppression des requêtes N+1 et amélioration UX/cycle de vie côté client avant merge sur `main`.
- **Références / Action recommandée** : `AuthChannelInterceptor.java`, `TeamService.java`, `GlobalExceptionHandler.java`, `ChatService.java`, `TeamControllerAndSecurityTest.java`, `ChatPanel.vue`, `TeamModal.vue`, `rplace.css`, `chat.css`.

### [2026-12-06] — Implémentation du Palier 1 : Carte à Biomes, Capitales & Territoires Contigus (`feat/palier-1-territoires`)
- **Date** : 2026-12-06
- **Agent / Tâche** : Orchestrateur — Implémentation complète Palier 1 sur `feat/palier-1-territoires`
- **Constat** :
  1. **Backend Modèle & Génération (`f7e7860`)** : ajout de `Biome` (`PLAINE`, `FORET`, `DESERT`, `GLACE`, `MONTAGNE`, `MER` avec `getCostMultiplier()` `MONTAGNE=2`, `MER=3`, autres `1`), extension de `Pixel` (`biome`, `is_capital`, index `idx_pixels_user_id`), extension de `PixelDTO` et `PixelRepository.findAllSimplified(int size)` + requêtes `existsByLastModifiedByAndIsCapitalTrue`, `findByIsCapitalTrue`, `findOwnedInArea`. Génération déterministe 2D via `BiomeGenerator` (`biomeSeed: 42` dans `config.yml`) dans `DatabaseInitService` (batching `1000`), et script de reset prod [`backend/scripts/reset_pixels_palier1.sql`](file:///d:/Documents/BaByDev/m1/m1_dwa/backend/scripts/reset_pixels_palier1.sql) (`TRUNCATE TABLE pixels;`).
  2. **Backend Règles, WS & Tests (`4e8a517`)** : `PixelService` applique le mode Pose de Capitale (`requests.size() == 1`, rayon de Tchebychev `> 10` contre toutes les capitales) vs Expansion (protection Capitale ennemie, contiguïté 4-voisins sans wrap sur les bords `[0, gridSize - 1]`) et les multiplicateurs de coût par biome sur `Wallet`. `PixelWSController` ajoute `@MessageExceptionHandler` publiant `{ message }` vers `/topic/errors/{username}` (sécurisé dans `AuthChannelInterceptor`). `mvn -B verify` sous JDK 17 (`C:\Program Files\Java\jdk-17.0.2`) : **`Tests run: 34, Failures: 0, Errors: 0, Skipped: 0`** (`BUILD SUCCESS`).
  3. **Frontend Vue 3 / Canvas (`0130e10`)** : ajout de `src/scripts/rplace/biomes.ts`, extension `PixelData` + `hasCapital` + souscription `/topic/errors/{username}` + coût effectif dans `rplace.ts` et `brushPanel.ts`, rendu Canvas 4 passes dans `rplaceBoard.ts` (biomes neutres, couleurs joueurs, frontières en pointillés à `scale >= 4`, étoile/bordure dorée Capitale), bandeau d'aide & blocage pinceaux `> 1×1` sans Capitale (`RPlace.vue`, `brushToggle.ts`, `BrushToggle.vue`, `CircleBrushToggle.vue`), tooltip biome/multiplicateur/Capitale dans `InfoPixel.vue`. `npm run type-check && npm run build-only` : exit `0` (`200` modules transformés).
- **Impact** : **Obligatoire au déploiement en production** : arrêter le backend, exécuter `TRUNCATE TABLE pixels;` (`backend/scripts/reset_pixels_palier1.sql`), puis redémarrer pour que `DatabaseInitService` régénère les `10 000` pixels avec leurs biomes.
- **Références / Action recommandée** : Effectuer la vérification manuelle en jeu (reset `pixels`, 6 biomes visibles, 2 comptes testant Capitale rayon `> 10`, contiguïté, pointillés temps réel et protection Capitale ennemie) avant de merger `feat/palier-1-territoires` dans `main`.

### [2026-12-06] — Implémentation du Palier 2 : Bâtiments `3×3`/`5×5`/`7×7`, Siège & Synergie Clicker (`feat/palier-2-batiments`)
- **Date** : 2026-12-06
- **Agent / Tâche** : Orchestrateur — Implémentation complète Palier 2 sur `feat/palier-2-batiments` (créée depuis `feat/palier-1-territoires`)
- **Constat** :
  1. **Backend Modèle, Config, Déploiement & Réparation (`4eb706a`)** : ajout des champs `size`, `maxHp`, `effectRadius` aux 7 `upgrades/*.yml` (`GARAGE`, `ENTREPOT`, `CARROSSIER`, `FACTORY`, `CONCESSION`, `AFFAIRES`, `EXPEDITION`), `UpgradeDefinition` et `GameConfigService`. Création de `Structure`, `StructureRepository`, `StructureDTO`, `DeployStructureRequest`, `StructureService` (déploiement `@Transactional` vérifiant slot non cassé/non déployé, zone `size×size` 100% possédée sans Capitale ni chevauchement, broadcast `CREATED` sur `/topic/structures`), `StructureController` (`GET /api/rplace/structures` public, `POST /api/rplace/structures/deploy` JWT). Extension de `Slot`/`SlotDTO` (`broken`, `deployedOnRplace`), `SlotService.repairSlot` (`50 %` du `basePrice`), `MapController` (`POST /api/user/clicker/map/repair`) et `SecurityConfig`.
  2. **Backend Siège, Synergies & Tests (`c43c53c`)** : activation de `@EnableScheduling` (`M1DwaApplication`), implémentation de `StructureScheduler` (cycle `60_000 ms` : siège si périmètre orthogonal ennemi `>= size`, destruction à `0 HP` avec `slot.broken = true` + broadcast `DESTROYED`, régénération `+1 HP` tous les 2 ticks hors siège + broadcast `UPDATED`, auto-expansion `FACTORY` `2 %` / `EXPEDITION` `5 %` avec broadcast `/topic/board`). Ajout des synergies dans `PixelService` (`CARROSSIER` cooldown `-200ms` plancher `400ms`, blocage écriture sous structure active, `GARAGE` `-15 %` r=5, `AFFAIRES` `-30 %` + annulation malus `MONTAGNE`/`MER` r=9, `CONCESSION` ennemie `×1.5` r=7, `EXPEDITION` ennemie `×2.0` r=10) et `ClickerService` (`slot.broken` exclu du clic/boost, `+10 %` gains colis par `ENTREPOT` déployé). `mvn -B verify` sous JDK 17 (`C:\Program Files\Java\jdk-17.0.2`) : **`Tests run: 44, Failures: 0, Errors: 0, Skipped: 0`** (`BUILD SUCCESS`).
  3. **Frontend Vue 3 / Canvas / Clicker (`69d3579`)** : création du store `src/stores/rplace/structures.ts`, souscription `/topic/structures` et chargement initial dans `rplace.ts`, reset lors du logout (`auth.ts`), rendu Canvas des sprites `S×S`, bordures et barres de PV + aperçu vert/rouge de déploiement (`rplaceBoard.ts`, `RPlace.vue`, `rplace.css`), détails structure dans `InfoPixel.vue`, badges/actions `Déployer sur r/place`, `Sur r/place (HP/MaxHP)`, `CASSÉ` et `Réparer (50%)` dans `MapSlot.vue`/`mapSlot.ts`/`mapStore.ts`, et synergies `ENTREPOT`/slots cassés dans `deliveryStore.ts` et `upgradeStore.ts`. `npm run type-check && npm run build-only` : exit `0` (`201 modules transformed`, build Vite `4.74s`).
- **Impact** : Au déploiement, le Palier 2 suppose que les schémas Palier 1 (`pixels.biome`, `pixels.is_capital`) soient déjà présents et nécessite la création/migration Hibernate de la table `structures` et de la colonne `slots.broken` (par défaut `false`).
- **Références / Action recommandée** : Effectuer les vérifications manuelles en jeu sur une BDD MariaDB active (déploiement `3×3`, siège/destruction/réparation `50 %`, synergies Clicker/Pixel) puis merger `feat/palier-1-territoires` et `feat/palier-2-batiments` vers `main`.

### [2026-12-06] — Campagne QA & Validation Locale de bout en bout (Palier 1 & Palier 2 sur `feat/palier-2-batiments`)
- **Date** : 2026-12-06
- **Agent / Tâche** : Orchestrateur QA & Validation Locale — Campagne de tests locale sur `feat/palier-2-batiments` (`06a67d0`)
- **Constat** :
  1. **Builds & Tests automatisés** : `mvn -B verify` avec JDK 17 (`C:\Program Files\Java\jdk-17.0.2`, le JDK `26.0.1` du PATH étant incompatible Lombok `1.18.30`) -> **`Tests run: 44, Failures: 0, Errors: 0, Skipped: 0`** (`BUILD SUCCESS`, JAR `target/m1dwa-server-0.2.0.jar`). Frontend (`frontend/rplace-client`) : `npm run type-check && npm run build-only` -> exit `0` (`201` modules transformés, build Vite en `5.45s` ; aucun test unitaire/lint front dans `package.json`).
  2. **Environnement QA isolé** : `backend/.env` pointant vers la BDD distante (`[REDACTED_PROD_DB_HOST]:3306/[REDACTED_PROD_DB_NAME]`) et le conteneur existant `rplaceclicker_serv` (`:8080`, image `backend-server` du `2026-12-01`) étant pré-Palier 1/2, la validation runtime a été exécutée sans les altérer sur un conteneur éphémère `mariadb:11.4` (`127.0.0.1:3307/rplacedb_qa`) + JAR Palier 2 sur `:8081` + vérification Vite dev `:5173` (`HTTP 200`).
  3. **Intégration REST / STOMP / MariaDB (`20/20 PASS`)** :
     - **Palier 1** : `GET /api/pixels` (`10 000` pixels, `6` biomes conformes en SQL `PLAINE:1259, FORET:3268, DESERT:2212, GLACE:1689, MONTAGNE:473, MER:1099`), JWT `401`/`200`, rejet `CONNECT` anonyme et `SUBSCRIBE /topic/errors/{autre}` STOMP, refus pinceau `> 1×1` avant Capitale, pose Capitale A `(15,15)`, refus Capitale B à Tchebychev `<= 10` (`(25,15)`), succès à `> 10` (`(26,15)`), refus non-adjacent 4-voisins, succès adjacent, multiplicateurs `MONTAGNE (×2 -> 20)` et `MER (×3 -> 30)`, protection Capitale ennemie (`"Impossible d'écraser une Capitale ennemie"` sur `/topic/errors/{username}`).
     - **Palier 2** : `GET /api/rplace/structures` (`[]`), refus déploiement hors-limites / non possédé / sur Capitale (`400`), déploiement `GARAGE 3×3` `(16,15)` (`200`, broadcast `/topic/structures` `CREATED`, `slot0.deployedOnRplace=true`, ligne SQL `structures`), refus redéploiement et chevauchement (`400`), protection écrasement sous structure active, synergie `GARAGE` (`-15 %` : `10 -> 9`), synergie `ENTREPOT` (`+10 %` sur plafond `sync` : `8500` refusé `400` avant déploiement puis accepté `200` après), siège réel `StructureScheduler` (`60 s` : `3` cases ennemies -> `WS UPDATED hp=9/10` ; puis fixture QA `hp=1` -> tick réel `WS DESTROYED`, `slot.broken=true`, blocages `deploy`/`boost`/`parcel=400`), réparation `POST /api/user/clicker/map/repair` (`200`, `broken=false`, débit `500` = `50 %` de `1000`).
     - **Non testés fonctionnellement en runtime** : régénération `+1 PV / 2 min` hors siège, auto-expansion `FACTORY (2 %)`/`EXPEDITION (5 %)`, modificateurs `CARROSSIER`/`AFFAIRES`/`CONCESSION`/`EXPEDITION` (couverts par tests unitaires backend `StructureSchedulerAndSynergyTest`) et rendu visuel Canvas/UI navigateur (`MANUEL REQUIS`).
  4. **Anomalie mineure d'environnement/observabilité relevée** : `rplaceclicker_serv` sur `:8080` tourne encore sur une ancienne image du `2026-12-01` (pré-Palier 1/2) face à une BDD distante ; avertissement bénin `ConsoleAppender` dans `logback-spring.xml` (aucune erreur `500`, CORS, Hibernate ou deadlock en runtime QA).
- **Impact** : Backend Palier 1 & Palier 2 validés de bout en bout en local (API/WS/BDD/Scheduler). Pour tester visuellement dans le navigateur sur `http://localhost:5173`, le conteneur `rplaceclicker_serv` (`:8080`) doit être reconstruit et un reset `pixels` (`TRUNCATE TABLE pixels;`) doit être arbitré sur la BDD cible si elle contient une ancienne grille.
- **Références / Action recommandée** : Effectuer la checklist visuelle navigateur (`http://localhost:5173`) puis valider la reconstruction Docker / migration BDD avant merge de `feat/palier-2-batiments`.

### [2026-12-06] — Débogage : anti-triche Clicker rejetant les bursts workers, colis en vol et bloquant `pendingSync`
- **Date** : 2026-12-06
- **Agent / Tâche** : Agent Spécialiste Diagnostic & Débogage — Diagnostic & correction anti-triche Clicker
- **Constat** :
  1. `ClickerService.calculateMaxPossibleGain()` (`ClickerService.java:221-233`) utilisait une moyenne lissée `passiveIncomePerSec * seconds` (rejetant les workers à cycle long > 4 s dès qu'un burst complétait sur une fenêtre courte), ignorait les colis collectés en vol (`carSprite.ts:63` -> `addParcelToDelivery` ajoute `weight * bonus` en plus du bonus au lancement, soit jusqu'à `(maxCarValue * entrepotMultiplier) + buildingBonusSum` par unité de poids), et appliquait `entrepotMultiplier` aux clics plutôt qu'au calcul complet tout en tronquant `secondsElapsed` à `toSeconds()` entier (`ClickerService.java:150`).
  2. Côté frontend, `frontend/rplace-client/src/stores/clicker/game.ts:30-62` conservait indéfiniment `pendingSync` lors d'un HTTP `400`, faisant cumuler tous les drones suivants jusqu'à bloquer définitivement toute synchronisation, et ne lissait pas les syncs trop rapprochés (< 1,5 s).
  3. Correction : `ClickerService.syncMoneys` calcule `secondsElapsed` en millisecondes (`/ 1000.0`, min `1.0`) ; `calculateMaxPossibleGain` compte les cycles discrets `Math.ceil(seconds / intervalSec)` par worker et intègre `maxValuePerWeight = (maxCarValue * entrepotMultiplier) + buildingBonusSum` ; 3 tests ajoutés dans `ClickerAntiCheatTest.java` ; `game.ts` purge le lot rejeté sur `400`, rappelle `upgradeStore.fetchState()` et lisse les appels rapprochés (`1500 ms`).
- **Impact** : `mvn -B verify` (`47` tests, `0` échec) et `npm run type-check && npm run build` (`201` modules, exit `0`) passent ; runtime contre MariaDB/navigateur `NON VÉRIFIÉ` tant que le backend n'est pas reconstruit/relancé.
- **Références / Action recommandée** : `ClickerService.java:150-245`, `ClickerAntiCheatTest.java`, `frontend/rplace-client/src/stores/clicker/game.ts:28-130`. Rebuilder/redémarrer le backend (`cd backend && docker compose up -d --build`) avant de retester en jeu.

### [2026-12-06] — Débogage rendu Canvas : décalage des frontières par étirement horizontal `gridSize + 0.15` (`rplaceBoard.ts`)
- **Date** : 2026-12-06
- **Agent / Tâche** : Agent Spécialiste Diagnostic & Débogage — Alignement pixels / frontières r/place
- **Constat** : Dans `frontend/rplace-client/src/scripts/rplace/rplaceBoard.ts:188`, `ctx.drawImage(offscreenCanvas, offsetX, 0, gridSize + 0.15, gridSize)` étirait la grille de `+ 0.15` unité monde en largeur, décalant progressivement les pixels rendus par rapport aux frontières en pointillés (et marqueurs/structures) tracés aux coordonnées entières. De plus, les bords extérieurs de la carte et la colonne/ligne `visMinX - 1` / `visMinY - 1` n'étaient pas inclus dans le tracé des frontières.
- **Impact** : Suppression de l'étirement (`gridSize` exact) et tracé complet des frontières sur `borderMinX..visMaxX` / `borderMinY..visMaxY` et bords `0`/`gridSize`. `npm run type-check && npm run build` passe (`exit 0`, `201` modules) ; rendu visuel navigateur `NON VÉRIFIÉ` (rechargement utilisateur requis).
- **Références / Action recommandée** : `frontend/rplace-client/src/scripts/rplace/rplaceBoard.ts:188-248`.

### [2026-12-06] — Application des retours de code review PR #56 (`feat/palier-2-batiments`)
- **Date** : 2026-12-06
- **Agent / Tâche** : Orchestrateur — Application complète des retours P0, P1 et P2 de la PR `#56` sur `feat/palier-2-batiments`
- **Constat** :
  1. **P0 — Anti-triche, sécurité `Slot` et sync Front/Back** : `ClickerService.syncMoneys` rejette désormais tout intervalle `< 1s` sans le rehausser et utilise un token bucket par utilisateur (`burstCreditByUserId`) limitant les bursts `WORKER` à un crédit non renouvelé à chaque appel. `SlotService` bloque `placeBuilding` sur un slot cassé, déployé ou non-`BUILDING`, et empêche `destroyBuilding` de remettre `broken = false` gratuitement. `PixelDTO` expose `free` (`boolean`, false par défaut) afin que `rplace.ts` ne déduise pas localement l'argent des pixels d'expansion passive. `auth.ts`/`rplace.ts` réinitialisent `isInitialLoaded` et rechargent grille + structures après reconnexion sans F5.
  2. **P1 — Contiguïté pinceau, concurrence, perf scheduler & synergies Front** : `PixelService` acquiert le verrou `Wallet` avant `hasCapital`/contiguïté/cooldown, re-contrôle les structures après `findAllInAreaWithLock`, et rejette atomiquement le coup de pinceau en cas de solde insuffisant. `StructureScheduler` remplace `findAll()` par la projection légère `PixelRepository.findAllGridOwnership()`, verrouille la case cible d'auto-expansion, et diffère les broadcasts STOMP via `TransactionSynchronization.afterCommit()`. Côté frontend, `biomes.ts`, `InfoPixel.vue`, `brushPanel.ts` et `rplace.ts` intègrent les modificateurs `GARAGE`/`AFFAIRES`/`CONCESSION`/`EXPEDITION` ainsi que le cooldown en millisecondes (`CARROSSIER` `-200ms`, plancher `400ms`) ; `rplaceBoard.ts`, `structures.ts` et `game.ts` corrigent désabonnement, démontage asynchrone, refresh sélectif et retry après `isSyncing`.
  3. **P2 — Robustesse, hygiène & tests** : borne sans overflow `x > gridSize - size` (`StructureService`), masquage des `RuntimeException` techniques sur `/topic/errors/{username}` (`PixelWSController`), reset `regenToggle = false` sous siège (`StructureScheduler`), suppression variable morte (`BiomeGenerator`) et `console.log` de debug. Extension de la suite JUnit 5 à **`56` tests** (`mvn -B verify` PASS) + validation `npm run type-check && npm run build-only` (`201` modules, PASS).
- **Impact** : Tous les points P0, P1 et P2 sont corrigés localement sur `feat/palier-2-batiments` ; prêt pour `git push` après accord utilisateur puis relecture finale de la PR `#56`.
- **Références / Action recommandée** : Valider le `git push` sur `origin/feat/palier-2-batiments` et poster le résumé sur la PR `#56`.
