## Résumé

<!-- Décrivez brièvement les changements apportés et leur objectif. -->

- Issue associée : `Closes #` <!-- Remplacer par le numéro d'issue ou supprimer si non applicable -->

## Type de changement

- [ ] `feat` : Nouvelle fonctionnalité
- [ ] `fix` : Correction de bug
- [ ] `refactor` : Refactoring sans changement fonctionnel
- [ ] `ci` : Workflow GitHub Actions / configuration CI
- [ ] `docs` : Documentation / `.agents/`
- [ ] `chore` : Maintenance, dépendances, configuration

## Périmètre impacté

- [ ] Backend (`backend/rplaceserv/`)
- [ ] Frontend (`frontend/rplace-client/`)
- [ ] Infra / Docker (`backend/docker-compose.yml`, `Dockerfile`, `.env.example`)
- [ ] GitHub / CI (`.github/`)
- [ ] Documentation (`CONTRIBUTING.md`, `docs/`, `.agents/`)

## Checklist avant merge

- [ ] Backend : `cd backend/rplaceserv && mvn -B verify` passe sans erreur
- [ ] Frontend : `cd frontend/rplace-client && npm run type-check && npm run build-only` passe sans erreur
- [ ] Aucun fichier `.env`, secret, token ou mot de passe commité
- [ ] Base de connaissances `.agents/` mise à jour si un changement structurant a été effectué (stack, ports, env, CI, résolution d'un point d'audit)
