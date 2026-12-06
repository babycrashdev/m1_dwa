# Spécification Technique — Palier 2 : Bâtiments `3×3`/`5×5`/`7×7`, Siège & Synergie Clicker

> **Statut** : `VALIDÉ POUR IMPLÉMENTATION` (`2026-12-06`)  
> **Branche cible recommandée** : `feat/palier-2-batiments` (depuis `main` après Palier 1)  
> **Dépendance** : Le **Palier 1** ([`palier_1_carte_territoires.md`](./palier_1_carte_territoires.md)) doit être en place (`Pixel.biome`, `Pixel.isCapital`, `ownerName`).

---

## 1. Arbitrages fonctionnels validés

1. **Flux unifié Clicker ↔ `r/place` (Option A)** :
   - Les bâtiments restent achetables et utilisables sur les `Slot` du Clicker dès le départ (aucun blocage de progression pour les nouveaux joueurs).
   - Un bâtiment placé sur un `Slot` du Clicker peut être **déployé sur `r/place`** (1 instance sur la carte par `Slot` équipé) pour activer ses pouvoirs territoriaux et bonus Clicker.
   - Si le bâtiment tombe à **`0 PV`** sur `r/place`, il est **détruit** (disparaît de la carte) et son `Slot` dans le Clicker passe à l'état **`broken = true`** (`CASSÉ`, production Clicker bloquée jusqu'à réparation).
2. **Réparation** : Un `Slot` `broken` peut être réparé dans le Clicker pour **`50 %` du `basePrice`** du bâtiment, ce qui retire l'état `broken` et autorise un nouveau déploiement sur `r/place`.
3. **Mécanique de Siège par encerclement (multi-joueurs)** :
   - Pour assiéger un bâtiment de taille `S×S` (`S ∈ {3, 5, 7}`), les attaquants doivent contrôler au moins **`S` cases adjacentes orthogonales** au périmètre du bâtiment.
   - **Multi-joueurs autorisés** : toute case adjacente qui n'appartient **pas** au propriétaire du bâtiment (appartenant à n'importe quel(s) autre(s) joueur(s)) compte pour l'encerclement. *(Les cases neutres non capturées ne comptent pas comme attaque.)*
   - **Perte de PV** : tant que `adjacentEnemyCount >= S`, le bâtiment perd **`1 PV` toutes les 1 minute**.
   - **Régénération de PV** : dès que `adjacentEnemyCount < S` (le propriétaire a repris le contrôle autour) et `hp < maxHp`, le bâtiment régénère **`1 PV` toutes les 2 minutes**.
   - À **`0 PV`** : destruction immédiate, disparition de `r/place`, et `Slot.broken = true` côté Clicker.

---

## 2. Catalogue des 7 Bâtiments (`upgrades/*.yml`)

*(Correspondance exacte avec les 7 `BUILDING` existants dans `backend/rplaceserv/src/main/resources/upgrades/*.yml` et leurs sprites `frontend/rplace-client/src/assets/building/`.)*

| Type (`Upgrade`) | Sprite | Taille (`S×S`) | PV max | Effet principal (`r/place` & synergie Clicker) |
|---|---|---|---|---|
| `GARAGE` | `garage.png` | `3×3` | `10` | Coût pixels du propriétaire **`-15 %`** dans un rayon de `5` cases. |
| `ENTREPOT` | `entrepot.png` | `3×3` | `12` | **`+10 %`** de production Clicker globale tant qu'il est intact sur `r/place`. |
| `CARROSSIER` | `carrossier.png` | `3×3` | `15` | Cooldown de pose de pixel réduit de **`-0.2 s`** par Carrossier actif (plancher `0.4 s`). |
| `FACTORY` | `factory.png` | `5×5` | `20` | **Expansion auto** : `2 %` de chance toutes les `1 min` de capturer `1` case neutre adjacente au territoire. |
| `CONCESSION` | `centre-commercial.png` | `5×5` | `25` | Coût des pixels alliés **`×1.5`** pour les ennemis dans un rayon de `7` cases. |
| `AFFAIRES` | `centre-daffaires.png` | `7×7` | `35` | Coût pixels alliés **`-30 %`** et **annule les malus `MONTAGNE`/`MER`** dans un rayon de `9` cases. |
| `EXPEDITION` | `expedition.png` | `7×7` | `50` | Coût des pixels alliés **`×2`** pour les ennemis dans un rayon de `10` cases + **expansion auto `5 % / min`**. |

*(Recommandation config : externaliser `size`, `maxHp` et `effectRadius` dans `upgrades/*.yml` ou un fichier `structures.yml` pour faciliter l'équilibrage.)*

---

## 3. Modèle de données (Backend)

### 3.1 Nouvelle entité `@Entity Structure` (`backend/.../model/Structure.java`)
Table `structures` :
- `id` (`Long`, PK auto-incrémentée)
- `owner` (`@ManyToOne User`, `user_id`, non null)
- `slot` (`@OneToOne Slot`, `slot_id`, unique, nullable si détaché)
- `buildingType` (`String`, non null : `GARAGE`, `ENTREPOT`, etc.)
- `x` (`int`, coin haut-gauche, non null)
- `y` (`int`, coin haut-gauche, non null)
- `size` (`int`, `3 | 5 | 7`, non null)
- `hp` (`int`, non null)
- `maxHp` (`int`, non null)
- `lastTickAt` (`LocalDateTime`)
- `regenToggle` (`boolean`, permet d'alterner 1 tick sur 2 pour le `+1 PV / 2 min` dans un cron à `1 min`)

### 3.2 Extension de `Slot` (`backend/.../model/Slot.java`) et `SlotDTO`
- Ajouter sur `Slot` : `@Column(nullable = false) private boolean broken = false;`
- Ajouter dans `SlotDTO` : `boolean broken` et `boolean deployedOnRplace` (dérivé de `StructureRepository.existsBySlot(slot)`).

### 3.3 DTO `StructureDTO`
```java
public record StructureDTO(
    Long id,
    String ownerName,
    String buildingType,
    int x,
    int y,
    int size,
    int hp,
    int maxHp,
    Long slotId
) {}
```

---

## 4. Logique métier & Scheduler (Backend)

### 4.1 Déploiement (`StructureService.deployStructure(username, slotIndex, x, y)`)
Exécuté dans `@Transactional` :
1. Vérifier que le `Slot` existe, appartient à `user`, a un `buildingType != null`, `broken == false`, et n'a pas déjà une `Structure` active.
2. Vérifier que la zone `[x, x + size - 1] × [y, y + size - 1]` est entièrement dans `[0, gridSize - 1]`.
3. Verrouiller la zone (`PixelRepository.findAllInAreaWithLock(...)`) :
   - Toutes les `size × size` cases doivent appartenir à `user` (`lastModifiedBy.id == user.id`).
   - Aucune case ne doit être une Capitale (`!isCapital`).
   - Aucun chevauchement avec une autre `Structure` existante (`StructureRepository.findOverlapping(...)` vide).
4. Créer et sauvegarder la `Structure` (`hp = maxHp`), puis broadcaster sur `/topic/structures` (`{"action":"CREATED","structure":...}`).

### 4.2 Intégration dans `PixelService` & `ClickerService`
- **`PixelService`** :
  - Empêcher l'écrasement d'une case occupée par une `Structure` tant que la structure existe (les attaquants doivent passer par le siège sur les cases adjacentes).
  - Appliquer les modificateurs de coût/cooldown des structures actives dans le rayon concerné (en évitant le N+1 : charger les structures de la zone ou toutes les structures actives en 1 requête).
- **`ClickerService` / `SlotService`** :
  - Dans `calculateMaxPossibleGain` et la collecte : ignorer les `Slot` dont `broken == true`, et appliquer le bonus `+10 %` par `ENTREPOT` déployé.
  - Ajouter `repairSlot(username, slotIndex)` : vérifie `slot.isBroken()`, débite `50 %` du `basePrice` depuis `Wallet`, passe `slot.setBroken(false)`.

### 4.3 Tâche planifiée de Siège & Expansion (`StructureScheduler`)
Activer `@EnableScheduling` et exécuter `@Scheduled(fixedRate = 60_000)` dans une méthode transactionnelle :
1. Charger toutes les `Structure` actives + les pixels de la grille (ou les pixels dans les zones englobantes des structures) en **batch** (zéro N+1 SQL).
2. Pour chaque `Structure` :
   - Compter les cases orthogonales adjacentes au périmètre `[x-1..x+S, y-1..y+S]` (hors intérieur du carré `S×S` et hors coins diagonaux) qui appartiennent à un utilisateur `!= owner`.
   - **Si `enemyCount >= size`** : décrémenter `hp` de `1`.
     - Si `hp <= 0` : supprimer `Structure`, passer `slot.setBroken(true)`, sauvegarder, et broadcaster `{"action":"DESTROYED","structureId":...,"slotId":...}`.
     - Sinon : sauvegarder `hp` et broadcaster `{"action":"UPDATED","structure":...}`.
   - **Sinon (`enemyCount < size`) et `hp < maxHp`** : inverser `regenToggle` ; un cycle sur deux (= toutes les `2 min`), incrémenter `hp` de `1` (max `maxHp`) et broadcaster `UPDATED`.
   - **Si `FACTORY` (`2 %`) ou `EXPEDITION` (`5 %`) et `hp > 0`** : tirage aléatoire ; en cas de succès, capturer 1 pixel neutre (`lastModifiedBy == null && !isCapital`) adjacent au territoire du propriétaire et broadcaster sur `/topic/board`.

---

## 5. API REST & WebSocket STOMP

| Canal / Endpoint | Méthode | Auth | Rôle |
|---|---|---|---|
| `/api/rplace/structures` | `GET` | Public | Liste initiale de toutes les `StructureDTO` actives. |
| `/api/rplace/structures/deploy` | `POST` | JWT | Déploie un `slotIndex` sur `(x, y)` de la grille `r/place`. |
| `/api/user/clicker/map/repair` | `POST` | JWT | Répare un `slotIndex` `broken` (`50 %` du `basePrice`). |
| `/topic/structures` | `STOMP` | Subscribe | Événements temps réel `CREATED`, `UPDATED` (PV), `DESTROYED`. |

---

## 6. Frontend Vue 3 (`frontend/rplace-client/`)

### 6.1 Store & `r/place` (`src/stores/rplace.ts` / `structures.ts` + `rplaceBoard.ts`)
- Charger `GET /api/rplace/structures` au boot avec `fetchInitialBoard()`, et écouter `/topic/structures`.
- Dessiner chaque `Structure` sur le Canvas aux coordonnées `(x, y)` sur `size × size` cases avec son sprite (`src/assets/building/*.png`), une bordure propriétaire, et une **mini barre de PV** au-dessus (visible quand `hp < maxHp` ou au survol).
- Ajouter un mode **« Déployer un bâtiment »** : prévisualisation fantôme `3×3`/`5×5`/`7×7` (verte si toutes les cases appartiennent au joueur et libres, rouge sinon) qui suit le curseur avant le clic de confirmation.

### 6.2 Interface Clicker (`MapSlot.vue`, `mapSlot.ts`, `mapStore`)
- Afficher le statut sur chaque slot :
  - **Déployé** : badge vert *« Sur r/place (HP/MaxHP) »*.
  - **Cassé (`broken`)** : badge rouge/gris *« CASSÉ »* + bouton **« Réparer (50 %) »** qui appelle `POST /api/user/clicker/map/repair`.
  - **Prêt à déployer** : bouton *« Déployer sur r/place »* qui bascule sur la vue grille en mode placement pour ce `slotIndex`.

---

## 7. Découpage suggéré pour l'équipe (3 développeurs)

| Lot / Dev | Périmètre |
|---|---|
| **Dev 1 — Backend Modèle & Déploiement** | Entité `Structure`, `Slot.broken`, `StructureRepository`, `StructureService.deployStructure`, `repairSlot`, endpoints REST `/api/rplace/structures*` & `/repair`. |
| **Dev 2 — Backend Siège, Effets & Tests** | `StructureScheduler` (`1 min` perte / `2 min` regen / expansion auto), modificateurs dans `PixelService` & `ClickerService`, broadcasts `/topic/structures`, tests JUnit 5. |
| **Dev 3 — Frontend Canvas & Clicker** | Store structures + STOMP `/topic/structures`, rendu sprites `S×S` + barre de PV + preview de pose sur `rplaceBoard.ts`, badges `DÉPLOYÉ`/`CASSÉ` et bouton `Réparer` dans `MapSlot.vue`. |

---

## 8. Critères de validation (Definition of Done)

1. **Tests Backend (`mvn -B verify` sous Java 17)** :
   - Déploiement refusé si le joueur ne possède pas toutes les cases `S×S`, si chevauchement ou si hors-limites.
   - Siège : `>= S` cases ennemies adjacentes retire `1 PV` au tick ; `< S` cases ennemies régénère `1 PV` tous les 2 ticks ; à `0 PV`, la structure est supprimée et `Slot.broken == true`.
   - Réparation à `50 %` remet `broken = false`.
2. **Build Frontend (`npm run type-check && npm run build-only`)** : passe sans erreur.
3. **Vérification manuelle** : déploiement `3×3` visible en temps réel sur `r/place`, siège par un autre compte jusqu'à destruction, affichage `CASSÉ` dans le Clicker puis réparation.
4. **Mise à jour `.agents/`** : mettre à jour `project_context.md` (table `structures`, colonne `slots.broken`, endpoints REST/WS) et `agent_notes.md`.
