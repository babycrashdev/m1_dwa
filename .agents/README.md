# Base de connaissances partagée — `.agents/`

Ce répertoire constitue la **source de vérité centrale, structurée et vivante** du projet **`m1_dwa`** (*RplaceClicker* / *CookieClicker × r/place*) pour tout agent IA et membre de l'équipe intervenant sur le dépôt.

> **Baseline initiale** : audit multi-agent réalisé le `2026-11-20` sur la branche `main` au commit [`3e9e678`](https://github.com/babycrashdev/m1_dwa/commit/3e9e678575fc06124ce142882eeb47987f428a2d) (`3e9e678575fc06124ce142882eeb47987f428a2d`, Merge PR #52, `2026-05-18`).

---

## Protocole obligatoire pour tout futur agent

### Règle 1 — Lecture prioritaire avant toute action
Avant toute exploration du code, analyse, modification ou tentative de déploiement, consulter **intégralement et dans l'ordre** les fichiers de ce dossier :
1. `.agents/README.md` (ce protocole)
2. `.agents/project_context.md` (stack réelle vérifiée, architecture, endpoints, ports, variables d'environnement, commandes)
3. `.agents/audit_etat_actuel.md` (état de santé, écarts doc/code, failles de sécurité, bugs, dette technique, matrice `P0/P1/P2`)
4. `.agents/agent_notes.md` (pièges transverses, décisions d'architecture, découvertes en cours)

> **Pourquoi ?** La documentation historique du dépôt (`README.md`, `CONTRIBUTING.md`, `CHANGELOG.md`, `docs/db_schema.md`, `docs/cad.md`, `docs/ARCHITECTURE.md`) est **partiellement ou massivement obsolète** par rapport à l'implémentation réelle. Se baser dessus sans vérifier `.agents/` ou le code source entraîne des erreurs de diagnostic et de lancement.

### Règle 2 — Mise à jour continue sans perte d'historique
À l'issue de toute tâche significative (correctif de sécurité ou de bug, évolution fonctionnelle, refonte Docker/CI, réconciliation de branche, mise à jour de dépendances ou de configuration) :
- Mettre à jour `.agents/project_context.md` si la stack, les ports, les variables d'environnement, le modèle de données, l'arborescence ou les commandes ont changé.
- Mettre à jour `.agents/audit_etat_actuel.md` en conservant l'historique utile : annoter les éléments corrigés avec le statut `[RÉSOLU — YYYY-MM-DD — <commit/PR>]` (ou `[ATTÉNUÉ]`), et mettre à jour le statut des vérifications qui étaient précédemment `NON VÉRIFIÉ`.
- Ne **jamais** effacer silencieusement un constat ou un historique utile.

### Règle 3 — Journalisation standardisée dans `.agents/agent_notes.md`
Consigner dans `.agents/agent_notes.md` (en ajout chronologique) toute découverte pertinente, contrainte technique, piège, contournement ou décision structurante utile aux prochains agents et développeurs.

Chaque entrée **doit impérativement** respecter le format suivant :

```markdown
### [YYYY-MM-DD] — Titre court et explicite
- **Date** : YYYY-MM-DD
- **Agent / Tâche** : <Nom de l'agent ou identifiant de la tâche>
- **Constat** : <Fait technique vérifié, sourcé `chemin:ligne` ou commande exacte + sortie>
- **Impact** : <Conséquence concrète sur le développement, les tests, la sécurité ou le déploiement>
- **Références / Action recommandée** *(optionnel)* : <Fichiers concernés ou action à suivre>
```

---

## Règles de rigueur factuelle

Tout contenu ajouté ou modifié dans `.agents/` doit respecter les exigences suivantes :
1. **Preuves factuelles obligatoires** : toute affirmation (version, port, dépendance, endpoint, faille, résultat de build ou de test) doit citer le chemin exact (`fichier:ligne`) ou la commande exécutée et sa sortie/code de retour réel.
2. **Zéro supposition** : ne jamais extrapoler une implémentation, un résultat de test ou une configuration non observée directement.
3. **Statut explicite `NON VÉRIFIÉ`** : si une commande, un build ou un test n'a pas pu être exécuté (service arrêté, dépendance absente, outillage manquant), l'indiquer explicitement avec la mention **`NON VÉRIFIÉ`** et la raison exacte.

---

## Inventaire des fichiers de `.agents/`

| Fichier | Rôle |
|---|---|
| [README.md](https://github.com/babycrashdev/m1_dwa/blob/main/.agents/README.md) | Charte et protocole obligatoire de consultation, mise à jour et journalisation pour tout agent. |
| [project_context.md](https://github.com/babycrashdev/m1_dwa/blob/main/.agents/project_context.md) | Fiche technique de référence : provenance Git, stack réelle vérifiée, architecture, modèle de données, API REST/WS, arborescence, ports, variables d'environnement et commandes exactes. |
| [audit_etat_actuel.md](https://github.com/babycrashdev/m1_dwa/blob/main/.agents/audit_etat_actuel.md) | État des lieux complet : résultats des vérifications exécutées, synthèse par périmètre, écarts doc/code, vulnérabilités de sécurité, bugs, dette technique, couverture de tests et matrice priorisée `P0 / P1 / P2`. |
| [agent_notes.md](https://github.com/babycrashdev/m1_dwa/blob/main/.agents/agent_notes.md) | Journal partagé des notes transverses, pièges techniques et décisions d'équipe (initialisé avec les 7 constats clés de l'audit baseline). |

---

## Statut Git de `.agents/`

Vérifié par `git check-ignore -v .agents/` (code retour `1`, sortie vide) : **le dossier `.agents/` n'est PAS ignoré par `.gitignore`**. Seul `.agent/` (au singulier) est ignoré à `.gitignore:2` (`# BMAD Ignores`).  
`.agents/` a donc vocation à être versionné dans Git afin de servir de mémoire partagée à l'ensemble de l'équipe (3 développeurs) et aux agents successifs.
