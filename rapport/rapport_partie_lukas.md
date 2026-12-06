# Partie Lukas Bouzom — Rapport Projet Intégré M2IA

- **Périmètre** : Ajout de deux fonctionnalités sur `m1_dwa` (**système d'équipes** et **chat temps réel**) + corrections suite à l'audit de PR.
- **Traces** : `rapport/traces_lukas/01_systeme_equipes.md`, `rapport/traces_lukas/02_chat_temps_reel.md`, `rapport/traces_lukas/03_audit_pr_corrections.md`.

---

## 1. Problème et objectifs

Sur notre projet `m1_dwa` (Spring Boot 3.2.3 / Java 17 / MariaDB + Vue 3 / Pinia / TypeScript, repris depuis `3e9e678`), je me suis chargé de l'ajout de deux fonctionnalités sociales sans casser l'existant :

- **Système d'équipes (`/api/teams/**`)** : création à `500 moneys` (nom unique de 3 à 30 caractères), 1 équipe par joueur, 10 membres max, adhésion sur invitation du chef, gestion par le chef (renommer, expulser, transférer, dissoudre), départ libre (transfert auto au membre le plus ancien ou suppression si vide), affichage dans `/api/user/me` et accès réservé aux utilisateurs authentifiés (JWT).
- **Chat global temps réel (`/app/chat`, `/topic/chat`)** : réservé aux joueurs connectés sur la vue `grid`, éphémère (remis à zéro au rechargement), réutilisant la connexion WebSocket STOMP unique `/ws`, limité à 200 caractères avec un cooldown d'1 s, affiché en texte brut (aucun `v-html`), avec retours d'erreur privés en gris clair italique sur `/user/queue/chat-errors`.

---

## 2. Collaboration avec l'IA

J'ai travaillé avec **Antigravity** (*Gemini 4 Neon Medium*) en ouvrant une conversation par sujet et en appliquant trois règles simples :
1. **Contexte ciblé** : je n'ai fourni que `.agents/project_context.md` et les 4 à 5 fichiers utiles (`User.java`, `SecurityConfig.java`, `WebSocketConfig.java`, `AuthChannelInterceptor.java`, `rplace.ts`…), pour éviter le bruit des anciens docs obsolètes du dépôt (`README.md`, `docs/cad.md`).
2. **Décisions métier avant le code** : j'ai demandé à l'IA de lister les ambiguïtés sans rien coder, puis j'ai tranché les règles avant qu'elle rédige les critères `Given / When / Then` et le plan.
3. **Vérification à chaque étape** : `Backend + tests Maven → Frontend + build Vite → tests à la main → audit PR`.

### Interactions marquantes
- **Incohérence repérée dans mon prompt (Conv. 2)** : j'avais fixé « 200 caractères max » et « chat global éphémère », mais laissé des exemples parlant de 300 caractères et de canaux d'équipe. L'IA l'a relevé et a réaligné la spec sur mes choix avant de coder.
- **Bug UI trouvé à la main malgré un build vert (Conv. 1)** : `vue-tsc` et `vite build` passaient sans erreur, mais sur `localhost:5173` les champs de `TeamModal.vue` restaient bloqués (`:disabled="teamStore.loading"` pendant le chargement initial, sans timeout, et modale non isolée du canvas). L'IA a corrigé le souci (`loading`/`submitting` séparés, timeout 8 s, `<Teleport to="body">`, `@mousedown.stop`/`@keydown.stop`), puis j'ai revalidé dans le navigateur.
- **Faille de sécurité P0 détectée par l'audit PR malgré 61 tests verts (Conv. 3)** : la revue de PR a montré que `AuthChannelInterceptor` ne vérifiait pas la destination sur `StompCommand.SEND`, permettant d'écrire directement sur `/topic/chat` ou `/topic/board` en contournant `ChatService` (usurpation de pseudo, limite 200 car., cooldown). L'audit a aussi relevé des points P1 (verrous `PESSIMISTIC_WRITE` manquants dans `TeamService`, requêtes `N+1`, `RuntimeException` trop large dans `GlobalExceptionHandler`, fermeture de `TeamModal` au logout, chevauchement CSS sous `1150px`). Tout a été corrigé et retesté dans la 3e conversation.
- **Blocages d'environnement** : verrou Windows sur le JAR pendant `spring-boot:repackage` (Conv. 1) et blocage Surefire/Mockito dans le sandbox résolu via `-javaagent:byte-buddy-agent` sous JDK 17 (Conv. 3).

---

## 3. Résultats et évaluation

- **Artefacts** : entités/repositories/services/contrôleurs et 12 DTOs côté backend (`Team*`, `Chat*`), stores Pinia `team.ts`/`chat.ts`, composants `TeamModal.vue` et `ChatPanel.vue`, et mise à jour de `.agents/`.

| Vérification | Résultat | Ce que ça couvre |
|---|---|---|
| **Tests backend (`mvn -B test`, JDK 17)** | **65 / 65 PASS** (`22 → 47 → 61 → 65`) | Règles métier, bornes exactes (`2/3/30/31` et `200/201` car., `10` membres, cooldown `1 s`), sécurité HTTP 401/403 et STOMP. |
| **Type-check & build front (`vue-tsc`, `vite build`)** | **OK** (`207` modules, `1,55 s`) | Typage TypeScript et compilation du bundle de production. |
| **Tests manuels (`localhost:5173` ↔ `8081`)** | **OK** (2 comptes en parallèle) | Équipes (création/invitation/départ), chat temps réel, erreurs privées, test XSS `<script>`, reset au F5. |
| **Audit de la PR** | **P0, P1 et P2 corrigés** | Sécurité STOMP `SEND`, verrous `PESSIMISTIC_WRITE`, requêtes `N+1`, UX/responsive. |

- **Limites** : les tests backend utilisent surtout Mockito (les verrous `PESSIMISTIC_WRITE` ne sont pas stress-testés en concurrence réelle sur MariaDB) et le frontend n'a pas encore de tests automatisés (Vitest/Playwright).

---

## 4. Bilan critique & ma contribution

L'IA m'a fait gagner beaucoup de temps sur le code répétitif (DTOs, stores, CSS, `+43` tests) et sur la formalisation des specs quand le contexte est bien ciblé. En revanche, elle ne suffit pas à garantir la fiabilité : la faille P0 sur `StompCommand.SEND` manquait autant dans son code que dans ses propres tests, et le bug de `TeamModal` n'est apparu qu'au test manuel. C'est bien la combinaison **décisions humaines + tests unitaires + test navigateur + audit externe de la PR** qui a rendu le résultat fiable.

**Ma contribution (Lukas Bouzom)** : cadrage métier, développement full-stack assisté par IA des **Équipes** et du **Chat temps réel**, tests manuels, correction de tous les points P0/P1/P2 de l'audit PR (`+43` tests) et export des 3 traces.
