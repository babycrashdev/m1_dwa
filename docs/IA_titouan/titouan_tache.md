# Tâche 2 — Évaluer et transformer du code avec un LLM

---

## Objectif

Demander au LLM une **modification** sur du code existant du projet, puis évaluer la proposition : behavior préservé, intégration au projet, API/dependencies correctes. Documenter les effets non locaux et la boucle Proposition → Évaluation → Feedback → Révision.

---

## Cible choisie : `isBoostReady` (SlotService.java:241-259)

Cette méthode privée est utilisée par `activateBoost` et `activateAllBoosts`. Elle calculecurrently un cooldown à partir de `config.getBoosts()` et des levels d'`Upgrade`, puis compare `slot.getLastBoostAt()` à un instant disponible via `plusNanos(totalWaitMs * 1_000_000L)`.

**Refactoring proposé au LLM** : remplacer `plusNanos(totalWaitMs * 1_000_000L)` par `Duration.ofMillis(totalWaitMs)` (équivalent pour un `long` en millisecondes), et simplifier la boucle de calcul du `reductionMs`.

**Behavior observable à préserver** : le même instant `nextAvailable` est calculé, la même condition de ready est retournée, les mêmes exceptions sont levées. Les tests existants (`mvn -B verify`, 21 tests) doivent continuer à passer.

---

## Prompt structuré à donner au LLM

```
Tâche : Refactorer la méthode privée `isBoostReady` de `SlotService.java`
       (backend/rplaceserv/src/main/java/com/example/m1dwa/service/SlotService.java:241-259).

Contexte : Java 17, Spring Boot 3, Spring Data JPA, MariaDB.
           La méthode est appelée par `activateBoost` et `activateAllBoosts`.
           Les tests existants (21 tests JUnit 5/Mockito) doivent continuer à passer.

Entrées : le fragment de code fourni ci-dessous (isBoostReady + les deux appelants).

Contraintes :
- Python 3 non applicable ici ; c'est Java 17.
- Aucune dépendance externe ajoutée.
- Le behavior observable doit être préservé : même `nextAvailable`, même condition,
  mêmes exceptions.
- La signature publique (méthode privée) est conservée.

Sortie attendue :
1. La méthode refactorée (code uniquement).
2. Une courte explication des modifications.
3. Les cas limites non couverts par les tests existants.

Critères :
- `slot.getLastBoostAt() == null` → ready = true.
- `nextAvailable` calculé identiquement avant/après.
- Les tests `mvn -B verify` passent avant/après.
```

---

## Évaluation de la proposition (4 étapes)

### 1. Behavior préservé
- Comparer l'implémentation avant/après : même `nextAvailable`, même condition de ready.
- Vérifier que les exceptions (`RuntimeException`) sont levées identiquement.
- Exécuter `mvn -B verify` avant et après la modification : même nombre de tests, même résultats.

### 2. Intégration au projet
- La méthode reste private et est appelée par `activateBoost` et `activateAllBoosts` (signature conservée).
- Les annotations `@Transactional` sont conservées.
- Les appels aux repositories (`slotRepository`, `upgradeRepository`, `walletRepository`) sont conservés.
- La méthode n'invente pas d'API : `Duration.ofMillis` existe en Java 17 (standard library).

### 3. API/dependencies correctes
- `java.time.Duration` est déjà importé dans le fichier (pas d'import added).
- `Math.pow`, `Math.max` sont conservés.
- Pas de nouvelle dépendance externe.

### 4. Effets non locaux
- Les appelants (`activateBoost`, `activateAllBoosts`) ne sont pas modifiés.
- Les contrôles/contrats (`Slot`, `Upgrade`, `SlotRepository`) sont préservés.
- Les tests existants ne régressent pas.
- Les endpoints REST (`POST /api/user/clicker/map/boost`, `/boost-all`) ne changent pas de behavior.

---

## Vérification (contrôles adaptés au risque)

| Controle | Property | Commande |
|---|---|---|
| Compilation | Validité syntaxique | `cd backend/rplaceserv && mvn -B verify` |
| Tests | Behavior sur cas choisis | `mvn -B verify` (21 tests, oracle fiable) |
| Analyse statique | Anomalies (ex. : nom non défini) | `mvn -B verify` + warnings javac |
| Type checker | Types cohérents | annotations Java conservées |
| Régression | Tests existants | `mvn -B verify` avant/après |
| Conformité projet | Conventions/contrats | revue de code + `SlotService.java` |

---

## Boucle Proposition → Évaluation → Feedback → Révision

1. **Génération** : le LLM produit la proposition refactorée.
2. **Examen** : comparer avant/après (behavior, intégration, API, effets non locaux).
3. **Exécution** : `mvn -B verify` avant et après.
4. **Tests** : si un test échoue → contre-exemple valide → propriété violée.
5. **Feedback** : signaler l'erreur au LLM (ex. : « le cooldown calculé diffère »).
6. **Correction** : le LLM propose une correction.
7. **Revalidation** : `mvn -B verify` à nouveau.

---

