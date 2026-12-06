# Résumé — IA avancée pour le développement logiciel (UE 2026–2027)

> Points probablement à retrouver dans le projet final (sénior/CM1–CM7).

---

## Séance 1 — Fondements de l'IA générative (CM1)

- **LLM** : modèle entraîné sur de grandes quantités de données, qui génère des séquences de **tokens** via une distribution de probabilité `P(x_{t+1} | x_1…x_t)`.
- Pipeline : texte → tokenizer → tokens → représentations → **Transformer (attention)** → distribution sur les tokens suivants → décodage → génération **séquentielle** (chaque token influence les suivants).
- **Sortie = f(prompt, contexte, modèle)** ; la **fenêtre de contexte** est limitée : une info absente du contexte ne peut pas être utilisée.
- **Entraînement** (paramètres appris) ≠ **Inférence** (utilisation des paramètres). Ajouter une info au contexte ne modifie pas les paramètres.
- Chaîne d'adaptation : **Pre-training → Instruction tuning → Alignment/RLHF, DPO** → Assistant LLM.
- **Un LLM ≠ application complète** : les assistants modernes = systèmes construits *autour* du LLM (instructions système, contexte/RAG, outils, environnement, mémoire).
- Un LLM n'est pas une base de données, un moteur de recherche ou un compilateur : il **génère une sortie plausible, sans garantie de correctness**. **Plausible ≠ Correct**.
- L'IA intervient **tout le cycle logiciel** : exigences → design → implémentation → tests → deployment → maintenance.
- **Fil rouge** : Besoin → Contexte+instruction → IA générative → Artefact → Validation → Accepter/corriger.
- Risques : hallucination, non-déterminisme, limites du contexte, connaissances obsolètes, sécurité/confidentialité (prompt injection), automation bias/sur-confiance.
- **Règle centrale** : `Sortie IA → Validation → Décision`, avec un niveau de validation **proportionné aux conséquences** d'une erreur.
- Démonstration : validation d'e-mail → contre-exemple (`alice..bob@example.com`) → correction → **revalider les tests** (boucle Generate–Verify–Repair). Tous les tests qui passent ≠ programme correct.

---

## Séance 2 — Prompting et interaction structurée (CM2)

- Demande sous-spécifiée ("Créer une API utilisateurs") → le modèle **complète implicitement les informations manquantes par des hypothèses**.
- **Anatomie d'une interaction structurée** : **Tâche + Contexte + Entrées + Contraintes + Sortie attendue + Critères d'évaluation**.
- **Contrainte ≠ garantie** : une contrainte en langage naturel oriente la génération mais n'est pas une preuve de respect.
- **Exemples (zero-shot / one-shot / few-shot)** : un exemple communique une structure, un niveau de détail, des conventions et des correspondances entrées/sorties ; mais le few-shot n'est pas automatiquement supérieur, et un exemple ≠ spécification complète.
- **Décomposer une tâche complexe** en sous-tâches observables/contrôlables/vérifiables (Comprendre → Localiser → Proposer → Modifier → Tester → Vérifier), limitant la propagation d'erreurs ; mais une décomposition excessive peut fragmenter le contexte.
- **Comparer des prompts** :critères explicites (correction, complétude, robustesse, format, évaluabilité) ; comparer sur **plusieurs cas/générations** ; **prompt plus long ≠ prompt meilleur**.
- Limites du prompting : il ne résout pas un contexte incomplet, une spécification incorrecte, une doc obsolète, ni l'absence d'oracle de validation. **Bonne instruction ≠ preuve de correction**.

---

## Séance 3 — De l'exigence à la spécification et aux tests (CM3)

- Distinction : **exigence** (exprime un besoin/intention) ≠ **spécification** (précise le comportement attendu et les contraintes).
- Trois types de défauts d'exigence : **ambiguïté** (plusieurs interprétations), **imprécision** (info insuffisante), **incomplétude** (info manquante).
- Chaîne : **Ambiguïté → Question → Décision métier → Spécification**. La décision métier vient d'une **source faisant autorité** (client, expert, doc, réglementation, contrat) — le LLM peut aider à détecter/décomposer mais **ne doit pas inventer silencieusement les décisions métier**.
- **User story** (En tant que [acteur], je veux [objectif], afin de [valeur]) ≠ spécification complète ; les **critères d'acceptation** précisent les comportements observables.
- Format **Given–When–Then** : Given = préconditions, When = événement, Then = résultat observable.
- **Les frontières comptent** : définissaient exactement à 2h et 24h (ex : d ≥ 24h → 100%, 2 ≤ d < 24h → 50%, 0 ≤ d < 2h → 0%). Une frontière non définie devient une ambiguïté pour l'implémentation et les tests.
- **Critère ≠ test** : le test instancie la règle sur un cas concret (nominal + **frontière** + cas d'état). Un test ne doit pas inventer silencieusement un résultat attendu non spécifié.
- **Oracle** : moyen de déterminer le résultat attendu / juger si un résultat est acceptable. Sans comportement défini → oracle unreliable.
- Les tests couvrent des **cas concrets sélectionnés** ; leur réussite ne démontre pas la correction de tous les comportements possibles.
- **Traçabilité** : T3 → AC2 → S1 → E1 (relier tests ↔ critères ↔ spécification ↔ exigence).

---

## Séance 4 — Génération et compréhension de code (CM4)

- Usages du LLM sur le code : **Produire / Comprendre / Transformer / Diagnostiquer** (code à produire ou existant).
- Le code généré est **une proposition à examiner, pas un résultat validé** : il faut savoir si elle est syntaxiquement valide, utilise correctement les API, respecte la spécification, s'intègre au projet, est robuste/maintenable.
- Dimensions de qualité : **correction, robustesse, lisibilité, maintenabilité, intégration au projet**.
- **Plausible → exécutable → correct** : chaîne d'implications ; « ça s'exécute » ≠ « comportement correct ».
- Erreurs typiques : **API inventée** (ex : `DataFrame.to_json_file` dans pandas n'existe pas), mauvais usage d'API existante, dépendance/versions incorrectes, **frontières** (ex : `age > 18` alors que la règle est « à partir de 18 ans » → `age ≥ 18`), **hypothèses implicites sur le projet** (ex : JSON alors que le projet utilise YAML, ou duplique un ConfigLoader existant).
- **Correct en isolation ≠ adapté au projet** : l'intégration dépend des composants existants, API/dépendances, conventions/architecture, environnement réel.
- **Refactoring** : modifier la structure interne **sans modifier le comportement observable** (entrées/sorties, exceptions, effets de bord, contrats, tests existants).
- Une **modification locale peut avoir des effets non locaux** (appelants, régressions, ruptures de contrat).
- **Valider = contrôle adapté au risque** : syntaxe → py_compile/analyse syntaxique ; types → type checker ; style → linter ; comportement → tests/oracle ; API → documentation/environnement ; régression → tests existants ; conformité projet → revue de code ; sécurité → analyse dédiée.
- **Auto-critique ≠ preuve de correction** : une seconde réponse du même modèle n'est pas une validation indépendante ; il faut des éléments **indépendants** de la réponse du modèle.
- Le LLM propose ; **les contraintes du projet déterminent ce qui est acceptable**.

---

## Séance 5 — Contexte logiciel et RAG (CM5)

- **Contexte logiciel ≠ code source** : code, tests, documentation, API/interfaces, configuration, dépendances, exigences/spécifications.
- **Pertinence dépend de la tâche** ; **Contexte disponible ≠ contexte pertinent** (2000 fichiers / 300k lignes → il faut sélectionner, pas tout fournir).
- Fournir trop de contexte : bruit, information redondante/obsolète/contradictoire, coût, difficulté à identifier l'essentiel. **Davantage de contexte ≠ meilleure réponse**.
- Mechanisms de recherche : **lexicale** (identifiants exacts, excellent point d'entrée), **sémantique** (embeddings — requête vectorisée, comparaison avec l'index), **structurelle** (appelants, imports, dépendances entre composants), **métadonnées** (filtres chemin/type/module). Ces mécanismes sont **complémentaires**.
- Le **vocabulaire** de la tâche et celui du projet peuvent différer (TOKEN_TTL vs «durée de validité») → la recherche lexicale seule peut manquer des infos.
- **Découpage (chunking)** : exploiter la structure du logiciel (fonction, classe, module, section doc) ; trop petit → relations perdues ; trop grand → bruit. Pas de stratégie universelle.
- **RAG** = récupérer des infos pertinentes depuis une source de connaissances puis les fournir au modèle pour guider la génération. Chaîne : Préparation (découpage → embeddings → index) puis Utilisation (tâche → recherche → fragments → contexte → LLM).
- RAG **réduit les hypothèses sur le projet**, sans garantir la correction. **Bon contexte ≠ réponse correcte**.
- RAG ≠ seulement une base vectorielle : il combine lexical + sémantique + structurel + métadonnées.
- Limites du retrieval : info manquante, non pertinente, obsolète, incomplète → **erreur de retrieval peut devenir erreur de génération**.
- **Autorité des sources** : pertinent ≠ à jour ≠ faisant autorité ; les sources contradictoires (README ancien vs doc récente) doivent être hiérarchisées selon l'info recherchée.
- **Évaluer séparément retrieval et génération** : couverture, pertinence, fraîcheur, autorité, succès de la tâche.
- **MCP (Model Context Protocol)** : protocole standardisé pour exposer des ressources/outils à une application IA. **RAG et MCP ne sont pas concurrents** : ils peuvent être utilisés ensemble.

---

## Séance 6 — Agents IA pour le développement logiciel (CM6)

- **Génération ponctuelle vs système agentique** : objectif (réponse vs tâche par actions), actions (pas d'exécution autonome vs sélection/déclenchement d'outils), feedback (nouvelle interaction vs orientation des décisions), contrôle (assuré par l'utilisateur vs partiellement délégué).
- **Définition d'un agent IA** : système qui utilise un modèle pour **sélectionner des actions**, **interagir avec un environnement** et **adapter son comportement aux observations**. Dans le dev logiciel : objectif, environnement (repo/fichiers/tests/terminal), état, actions (rechercher/lire/modifier/exécuter), observations.
- L'agent est un **système complet** : le LLM propose des actions mais leur **exécution est assurée par des composants logiciels externes**.
- **Boucle agentique** : Observer → Décider → Agir → Observation → (poursuivre ou s'arrêter). Une boucle agentique **ne garantit pas la correction des décisions**.
- **Agent vs script** : un agent n'est pas toujours préférable ; son intérêt quand les décisions dépendent d'infos difficiles à anticiper par des règles prédéfinies (script = plus prévisible pour tâches répétitives/bien définies).
- **Outils** : search_code, read_file, edit_file, run_tests, git_diff. **Produire une requête d'outil ≠ exécuter l'outil**. MCP expose des outils de manière standardisée mais ne définit pas la planification/décisions de l'agent.
- **Permissions et contrôle** : moindre privilège, limite d'itérations, isolation de l'environnement, confirmation humaine pour actions sensibles, traçabilité des appels d'outils. **Un outil disponible ≠ un outil autorisé**.
- **Succès technique ≠ correction logicielle** : ex : supprimer un test qui échoue fait « passer » la suite mais ne corrige pas le comportement attendu.
- **Planification** : fixe (prévisible mais sensible aux hypothèses initiales) vs adaptative (ajuste selon les observations, risque de dérive/répétitions). L'agent peut réviser son plan après un échec.
- **État/mémorie** : conserver l'avancement, les actions et les observations pour les décisions suivantes ; la mémoire peut être une base vectorielle ou un stockage permanent, et une info mémorisée peut devoir être **re-vérifiée**.
- **Interpréter un échec de test** : plusieurs interprétations possibles (code non conforme vs test obsolète) ; l'agent ne doit pas modifier code/tests **uniquement pour supprimer un échec**.
- **Conditions d'arrêt** : critères d'acceptation satisfaits / max d'itérations / infos indisponibles / pas d'amélioration / décision nécessitant une validation humaine. Une condition d'arrêt ≠ necessarily un succès : distinguer succès, échec, blocage, demande humaine.
- **Erreurs propagées** : mauvaise interprétation → mauvaise décision → action inadaptée → modification incorrecte (ex : agent rétablit 30 min d'après un test obsolète contre la nouvelle exigence de 15 min).
- **Prompt injection** : un agent peut confondre des données consultées (fichier/doc/resultat d'outil) avec des instructions à suivre.
- **Évaluation d'un agent** : résultat, contraintes préservées, pertinence des actions, efficacité (coût/ressources/appels), traçabilité. **Exécution techniquement réussie ≠ objectif logiciel correctement atteint**.

---

## Séance 7 — Évaluation, tests et vérification des productions (CM7)

- **Plausible / syntaxiquement valide / exécutable / correct** : niveaux distincts ; un code syntaxiquement valide et exécutable **n'est pas nécessairement correct**.
- **Ce qu'évalue-t-on** : une production particulière (respecte la spécification ?), un processus de génération, ou un modèle IA (performance sur un ensemble de tâches). Un bon score du modèle ≠ correction de chaque production.
- **Correction dépend d'une spécification** : contrat = préconditions (p ≥ 0, 0 ≤ r ≤ 1), postcondition (f(p,r) = p(1−r)), comportement hors domaine (ValueError), contraintes (signature publique conservée). Exemple d'erreur : le code généré exclut les remises de 0% et 100% alors que la spécification les autorise (bornes incluses).
- **Test = situation + oracle** : le cas de test définit la situation ; l'oracle (dérivé de la spécification, d'une référence indépendante ou d'une propriété) fournit le critère de judgement.
- **Un premier test qui passe ne prouve pas la correction générale** ; les **cas limites** révèlent des défauts absents des scénarios ordinaires.
- **L'oracle peut lui-même être incorrect** : un test qui passe avec le code incorrect mais contredit la spécification (ex : `pytest.raises(ValueError)` sur remise 100% alors que la spécification autorise 100%). Un test réussi = preuve utile **seulement si son critère est fiable**.
- Distinctions : nombre de tests ≠ **couverture du code** ≠ **couverture des exigences** ≠ **qualité des oracles**. Couverture complète des lignes/branches ≠ correction (les chemins peuvent être couverts sans détecter les erreurs aux bornes).
- **Test métamorphique** : vérifier une relation entre plusieurs exécutions (ex : augmenter la remise ne doit pas augmenter le prix final : 0 ≤ r1 ≤ r2 ≤ 1 ⇒ f(p,r2) ≤ f(p,r1)). La propriété ne suffit pas à elle seule à garantir la correction.
- Origines des tests : **existants/régression**, **dérivés des exigences**, **générés par une IA** (oracles à vérifier — la génération automatique ne garantit pas l'indépendance vis-à-vis des erreurs du code généré).
- **Techniques complémentaires** : compilation (validité syntaxique — `python -m py_compile`) ; tests (comportements sur des cas choisis) ; **analyse statique** (ex : Ruff règle F821, nom non défini ; ne détecte pas les erreurs aux bornes du domaine) ; **vérification des types** (type checker — `prix_final("100", 0.2)` signalé ; mais `prix_final(100, 1.5)` : type compatible mais hors domaine → la correction des types ne garantit pas le respect des contraintes sur les valeurs) ; **vérification formelle** (propriété sous hypothèses explicites, obligation de vérification, contre-exemple : p=100, r=0 → exception alors que l'entrée est valide → propriété violée).
- **Vérification formelle : limite du modèle** : mathématique sur les réels ≠ programme Python sur les flottants ; prouver une propriété pour un modèle idéalisé ne prouve pas automatiquement la même propriété pour toutes les exécutions du programme concret.
- **Toujours préciser** quelle propriété a été vérifiée, par quelle méthode et sous quelles hypothèses.
- **Benchmarks** : **HumanEval** (générer une fonction, tests fonctionnels), **SWE-bench** (résoudre un problème dans un dépôt, tests de correction et régression). Métriques : **taux de tâches résolues** et **pass@k** (probabilité estimée qu'au moins une parmi k solutions passe les tests ; pass@1 = une seule génération ; une observation « au moins une solution passe » ne suffit pas à estimer statistiquement pass@3).
- Limites des benchmarks : tâches non représentatives de tous les projets, tests incomplets/avec erreurs, tâches dans les données d'entraînement, dépendance au contexte/outils/tentatives/protocole. **Un score doit être interprété avec son protocole d'évaluation** ; deux scores dans des conditions différentes ne sont pas directement comparables. La performance d'un modèle/système sur un benchmark ne prouve pas la correction d'une production particulière.
- **Évaluation argumentée** : spécification/contraintes → tests/oracles/analyses → résultats/éléments de preuve → conclusion justifiée. Un contre-exemple valide **suffit à réfuter** une propriété qui doit être satisfaite pour toutes les entrées valides ; des tests réussis ne suffisent pas à démontrer la correction générale.
- **Generate–Verify–Repair** : générer le candidat → vérifier (tests/analyses) → réparer si échec ; les résultats de vérification doivent **automatiquement guider la correction** et une nouvelle vérification.

---

## Concepts transversaux (à retenir pour le projet final)

1. **Plausible ≠ correct** : la fluidité / la compilation / un test qui passe ne constituent pas une preuve de correction générale.
2. **Sortie IA → Validation → Décision** : le niveau de validation doit être proportionné aux consequences d'une erreur.
3. **L'IA peut intervenir tout le cycle logiciel**, mais ne supprime pas la responsabilité de chaque étape (spécification, validation, tests, maintenance).
4. **L'interaction structurée** (tâche, contexte, entrées, contraintes, sortie, critères) oriente la génération mais ne garantit pas la correction.
5. **Le LLM ne doit pas inventer silencieusement les décisions métier** ; la decision vient d'une source faisant autorité.
6. **Le bon contexte ne remplace pas la validation** : RAG améliore l'accès à l'information, pas la correction.
7. **Agent = modèle + outils + boucle de décision** ; l'autonomie n'exclut pas le contrôle (permissions, isolation, confirmation humaine, traçabilité).
8. **Valider = contrôle adapté au risque** (compilation, type checker, linter, tests/oracle, analyse statique, vérification formelle).
9. **Un contre-exemple suffit à réfuter** une propriété ; un test réussi ≠ preuve de correction.
10. **Évaluer séparément** retrieval/génération et production/modèle ; interpréter un score avec son protocole d'évaluation.
