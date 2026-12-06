# Spécification Technique — Palier 1 : Carte à Biomes, Capitales & Territoires Contigus

> **Statut** : `VALIDÉ POUR IMPLÉMENTATION` (`2026-12-06`)  
> **Branche cible recommandée** : `feat/palier-1-territoires` (depuis `main`)  
> **Prérequis** : Socle `P0`/`P1` mergé sur `main`. **Attention : le passage en production de ce palier implique un reset complet de la table `pixels`.**

---

## 1. Arbitrages fonctionnels validés

1. **Reset de la grille** : À l'activation du Palier 1, la grille `100×100` est réinitialisée (`TRUNCATE` / régénération par `DatabaseInitService`) afin d'attribuer un biome à chaque case et repartir d'une carte vierge.
2. **Couleurs des joueurs (Option A)** : Les joueurs conservent leurs couleurs achetées dans la boutique pour dessiner dans leur territoire. Les **frontières en pointillés** sur le Canvas délimitent les propriétaires.
3. **Rayon de protection des Capitales** : Interdiction de poser une Capitale à **`10` blocs ou moins** (distance de Tchebychev `max(|dx|, |dy|) <= 10`, soit un carré de `21×21` centré sur toute Capitale existante).
4. **Capitale ennemie protégée (Palier 1)** : Tant que les bâtiments/PV du Palier 2 ne sont pas implémentés, une case marquée `isCapital = true` appartenant à un autre joueur **ne peut pas être écrasée**.
5. **Pinceaux (`place-brush`) & Contiguïté** :
   - Impossible d'utiliser un pinceau (`requests.size() > 1`) tant que le joueur n'a pas posé sa Capitale.
   - Une fois la Capitale posée, un coup de pinceau est valide dès qu'**au moins 1 pixel du bloc** est adjacent (4-voisins : Nord, Sud, Est, Ouest) à un pixel déjà possédé par le joueur.
6. **Biomes (Palier 1)** : 6 biomes (`PLAINE`, `FORET`, `DESERT`, `GLACE`, `MONTAGNE`, `MER`) générés de manière déterministe au démarrage.
   - `MONTAGNE` : coût de capture **`×2`**.
   - `MER` : coût de capture **`×3`** *(chère mais non bloquante, afin de ne jamais enfermer un joueur sur une île)*.
   - `PLAINE`, `FORET`, `DESERT`, `GLACE` : coût **`×1`** en Palier 1 *(serviront aux bonus de bâtiments aux Paliers 2/3)*.

---

## 2. Modèle de données & Persistance (Backend)

### 2.1 Nouvel enum `Biome`
Créer `com.example.m1dwa.model.Biome` :
```java
public enum Biome {
    PLAINE,
    FORET,
    DESERT,
    GLACE,
    MONTAGNE,
    MER
}
```

### 2.2 Extension de `Pixel` (`backend/.../model/Pixel.java`)
Ajouter les champs suivants sur l'entité `@Entity Pixel` :
- `@Enumerated(EnumType.STRING)` `@Column(nullable = false, length = 20)` `private Biome biome = Biome.PLAINE;`
- `@Column(nullable = false)` `private boolean isCapital = false;`

*(Note : conserver la contrainte unique `{"x", "y"}` et ajouter idéalement un index sur `user_id` si absent pour accélérer les vérifications de contiguïté.)*

### 2.3 Extension de `PixelDTO` (`backend/.../dto/PixelDTO.java`)
Étendre le record :
```java
public record PixelDTO(
    int x,
    int y,
    String color,
    long price,
    String ownerName,
    LocalDateTime lastModifiedAt,
    Biome biome,
    boolean isCapital
) {}
```
Mettre à jour la projection JPQL `PixelRepository.findAllSimplified(int size)` en conséquence (`p.biome, p.isCapital`).

### 2.4 Requêtes `PixelRepository` à ajouter
- `boolean existsByLastModifiedBy(User user);` (ou `boolean existsByLastModifiedByAndIsCapitalTrue(User user);`) : savoir si le joueur a déjà posé sa Capitale (ou possède encore au moins un pixel).
- `List<Pixel> findByIsCapitalTrue();` : récupérer les coordonnées de toutes les capitales existantes pour vérifier le rayon de protection `<= 10`.
- Vérification de contiguïté 4-voisins pour un ensemble de coordonnées ou en mémoire locale sur la requête :
  - `boolean existsAdjacentOwnedPixel(User user, ...)` ou charger les pixels voisins (`x ± 1`, `y ± 1`) du bloc demandé.

---

## 3. Génération de la carte (`DatabaseInitService`)

Dans `backend/.../service/DatabaseInitService.java` :
- Lors de la création des `10 000` pixels (`gridSize = 100`), calculer le `Biome` de chaque `(x, y)` via une fonction de **bruit 2D déterministe** (Simplex/Value Noise avec graine fixe configurable dans `config.yml`, ex. `biomeSeed: 42`) pour obtenir des régions naturelles (océans/mers, chaînes de montagnes, forêts, plaines, déserts, zones polaires aux bords ou par bruit d'humidité/température).
- **Important** : utiliser le batching JPA (`saveAll` par tranches de `1000` déjà présent) et s'assurer que le reset de grille pour le déploiement Palier 1 est documenté (script SQL `TRUNCATE TABLE pixels;` ou migration manuelle lors de la mise en prod).

---

## 4. Logique métier & Règles d'exécution (`PixelService` & `PixelWSController`)

Dans `PixelService.placePixels(List<PlacePixelRequest> requests, String username)` :

### 4.1 Détection du mode « Pose de Capitale » vs « Expansion »
1. Vérifier si `user` possède déjà une Capitale (`pixelRepository.existsByLastModifiedByAndIsCapitalTrue(user)`).
2. **Si NON (pose de Capitale)** :
   - Interdire si `requests.size() > 1` (*« Vous devez d'abord poser votre Capitale (1 pixel) »*).
   - Vérifier qu'aucune Capitale existante `(cx, cy)` n'est à distance `max(|x - cx|, |y - cy|) <= 10`. Si trop proche → lever une `IllegalArgumentException("Trop proche d'une Capitale existante (rayon min. 10 blocs)")`.
   - Vérifier que la case cible n'appartient pas déjà à une autre Capitale (`!pixel.isCapital()`).
   - Marquer `pixel.setCapital(true)` (et `userStats` / `wallet` normalement ; le coût inclut le modificateur du biome).
3. **Si OUI (expansion de territoire)** :
   - **Protection Capitale** : si une des cases ciblées a `pixel.isCapital() == true` et appartient à un autre joueur → rejeter (`IllegalArgumentException("Impossible d'écraser une Capitale ennemie")`).
   - **Contiguïté 4-voisins** : vérifier qu'au moins **1 pixel** de `requests` est adjacent (`(x±1, y)` ou `(x, y±1)`) à un pixel **déjà** possédé par `user` (`lastModifiedBy.id == user.id`) avant ce coup.
     - *Note* : respecter les bornes `[0, gridSize - 1]` (sans wrap vertical ; décider explicitement si le wrap horizontal `0 <-> 99` du pinceau s'applique ou non aux 4-voisins — recommandé : pas de wrap sur la carte monde).
     - Si aucun voisin n'appartient à `user` → rejeter (`IllegalArgumentException("Vous ne pouvez poser que sur ou à côté de votre territoire")`).

### 4.2 Calcul du prix avec modificateur de biome
Pour chaque pixel cible :
- Base = `pixel.getPrice()` (ou `initialPrice` si jamais initialisé).
- Multiplicateur biome :
  - `MONTAGNE` → `× 2`
  - `MER` → `× 3`
  - Autres → `× 1`
- Débiter le total exact calculé depuis `Wallet` (comme actuellement avant `saveAllAndFlush`).

### 4.3 Retour d'erreur WebSocket vers le client
Actuellement, une exception dans `PixelWSController` ne remonte pas proprement d'alerte lisible à l'utilisateur :
- Ajouter un `@MessageExceptionHandler(IllegalArgumentException.class)` dans `PixelWSController` envoyant un message d'erreur ciblé à l'utilisateur (ex. via `SimpMessagingTemplate.convertAndSendToUser(username, "/queue/errors", ...)` ou `/topic/errors/{username}` selon la config `WebSocketConfig`) afin que le frontend affiche la raison exacte du refus (rayon 10 blocs, non contigu, solde insuffisant, etc.).

---

## 5. Frontend Vue 3 & Rendu Canvas (`frontend/rplace-client/`)

### 5.1 Store `rplace` (`src/stores/rplace.ts`)
- Étendre `PixelData` avec :
  - `biome?: 'PLAINE' | 'FORET' | 'DESERT' | 'GLACE' | 'MONTAGNE' | 'MER'`
  - `isCapital?: boolean`
- Ajouter un getter `hasCapital` (vérifie si un pixel dans `pixels` a `isCapital === true && ownerName === authStore.user?.username`).
- Souscrire au canal d'erreur STOMP pour afficher un toast / message dans `errorMessage`.

### 5.2 Rendu Canvas (`src/scripts/rplace/rplaceBoard.ts`)
Organiser le rendu sur le Canvas en 4 passes légères :
1. **Couche 1 — Fond Biomes** : si un pixel n'a pas de `ownerName` (territoire neutre), afficher une couleur pastel douce associée à son `biome` (ex. `PLAINE` vert tendre, `FORET` vert sapin doux, `DESERT` sable, `GLACE` bleu glacier, `MONTAGNE` gris pierre, `MER` bleu océan) au lieu du blanc uniforme `#FFFFFF`.
2. **Couche 2 — Couleur joueur** : si `ownerName` est renseigné, afficher `pixel.color`.
3. **Couche 3 — Frontières en pointillés** *(calcul 100 % frontend)* :
   - Sur la zone visible à l'écran (`viewport`), pour chaque pixel possédé (`ownerName != null`), vérifier ses voisins droite `(x+1, y)` et bas `(x, y+1)`.
   - Si le propriétaire diffère (`pixel.ownerName !== neighbor.ownerName`), tracer un trait **pointillé** (`ctx.setLineDash([...])`) le long de l'arête commune.
   - *(Optimisation 60 FPS : ne tracer les pointillés que lorsque le niveau de zoom rend les cases >= 4 px à l'écran.)*
4. **Couche 4 — Marqueur Capitale** : pour les pixels `isCapital === true`, dessiner une bordure dorée / petite couronne ou étoile centrée sur la case.

### 5.3 UX & Interface (`RPlace.vue` / panneau d'info)
- Si `!hasCapital` : afficher un bandeau d'aide clair : *« Posez votre Capitale (1 pixel, à plus de 10 blocs des autres capitales) pour fonder votre territoire ! »* et désactiver la sélection des pinceaux `> 1×1`.
- Au survol (`hoveredPixelData`) : afficher le **biome**, le **multiplicateur de coût** (`×2`, `×3`), le propriétaire et le badge **Capitale** si applicable.

---

## 6. Découpage suggéré pour l'équipe (3 développeurs)

| Lot / Dev | Périmètre | Fichiers principaux |
|---|---|---|
| **Dev 1 — Backend BDD & Génération** | Enum `Biome`, champs `Pixel` + `PixelDTO`, bruit 2D déterministe dans `DatabaseInitService`, requêtes `PixelRepository`. | `Pixel.java`, `Biome.java`, `PixelDTO.java`, `PixelRepository.java`, `DatabaseInitService.java` |
| **Dev 2 — Backend Règles & WS** | Logique Capitale (rayon `10`), contiguïté 4-voisins, protection Capitale, multiplicateur prix biome, `@MessageExceptionHandler` WS + tests JUnit 5. | `PixelService.java`, `PixelWSController.java`, `WebSocketConfig.java`, `src/test/...` |
| **Dev 3 — Frontend Canvas & UX** | Extension `PixelData`, rendu biomes + frontières pointillées + icône Capitale sur Canvas, bandeau Capitale, tooltip biome/coût, affichage erreurs WS. | `rplace.ts`, `rplaceBoard.ts`, `RPlace.vue` (et sous-composants) |

---

## 7. Critères de validation (Definition of Done)

1. **Tests Backend (`mvn -B verify` sous Java 17)** :
   - Tous les tests existants (21) passent + nouveaux tests unitaires couvrant :
     - Pose de Capitale autorisée hors rayon `10`, refusée à distance `<= 10` ou avec pinceau `> 1×1`.
     - Expansion refusée si non adjacente (4-voisins) à un pixel possédé.
     - Expansion autorisée si au moins 1 pixel du pinceau touche le territoire.
     - Refus d'écraser une Capitale ennemie.
     - Application exacte des multiplicateurs `MONTAGNE (×2)` et `MER (×3)` sur le `Wallet`.
2. **Build Frontend (`npm run type-check && npm run build-only`)** : passe sans erreur TypeScript ni Vite.
3. **Vérification manuelle en jeu** :
   - Après reset de `pixels`, les 6 biomes apparaissent sur la carte.
   - Deux comptes distincts peuvent poser leur Capitale à > 10 blocs, s'étendre par contiguïté, voir leurs frontières en pointillés en temps réel via WebSocket, et ne peuvent pas écraser la Capitale adverse.
4. **Mise à jour `.agents/`** : mettre à jour `project_context.md` (nouveaux champs `Pixel` / `Biome`, canal d'erreur WS) et `agent_notes.md` après implémentation.
